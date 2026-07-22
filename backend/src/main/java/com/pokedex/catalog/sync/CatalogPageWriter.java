package com.pokedex.catalog.sync;

import com.pokedex.catalog.Card;
import com.pokedex.catalog.CardPrice;
import com.pokedex.catalog.CardPriceId;
import com.pokedex.catalog.CardPriceRepository;
import com.pokedex.catalog.CardRepository;
import com.pokedex.catalog.CardSet;
import com.pokedex.catalog.CardSetRepository;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
import com.pokedex.core.lookup.PriceSource;
import com.pokedex.core.lookup.PriceSourceRepository;
import com.pokedex.core.lookup.PrintingType;
import com.pokedex.core.lookup.PrintingTypeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Writes one page of upstream payloads into the catalog tables.
 *
 * <p>Separate from {@link CatalogSyncService} so each page commits in its own
 * transaction: a full sync is ~130 requests over several minutes, and a failure at
 * page 90 should leave pages 1–89 durably stored rather than rolling back the lot.
 */
@Component
public class CatalogPageWriter {

    private static final Logger log = LoggerFactory.getLogger(CatalogPageWriter.class);

    /** Upstream renders dates as "1999/08/14". */
    private static final DateTimeFormatter UPSTREAM_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    /**
     * Cardmarket prices a card as a whole rather than per printing, so its main block
     * is filed under "normal" and its reverse-holo block under "reverseHolofoil". The
     * labels are approximate; what matters is that a card's Cardmarket series is
     * compared only against itself, which is all the momentum signal needs.
     */
    private static final String CARDMARKET_DEFAULT_PRINTING = "normal";
    private static final String CARDMARKET_REVERSE_PRINTING = "reverseHolofoil";

    private final CardRepository cards;
    private final CardSetRepository sets;
    private final CardPriceRepository prices;
    private final PrintingTypeRepository printingTypes;
    private final PriceSourceRepository priceSources;

    public CatalogPageWriter(CardRepository cards,
                             CardSetRepository sets,
                             CardPriceRepository prices,
                             PrintingTypeRepository printingTypes,
                             PriceSourceRepository priceSources) {
        this.cards = cards;
        this.sets = sets;
        this.prices = prices;
        this.printingTypes = printingTypes;
        this.priceSources = priceSources;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int writeSets(List<SetPayload> payloads) {
        for (SetPayload payload : payloads) {
            CardSet set = sets.findById(payload.id()).orElseGet(() -> new CardSet(payload.id()));
            set.setName(payload.name());
            set.setSeries(payload.series());
            set.setPrintedTotal(payload.printedTotal());
            set.setTotal(payload.total());
            set.setReleaseDate(parseDate(payload.releaseDate()));
            if (payload.images() != null) {
                set.setSymbolUrl(payload.images().symbol());
                set.setLogoUrl(payload.images().logo());
            }
            set.setSyncedAt(Instant.now());
            sets.save(set);
        }
        return payloads.size();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int writeCards(List<CardPayload> payloads) {
        int written = 0;
        for (CardPayload payload : payloads) {
            if (payload.set() == null || payload.set().id() == null) {
                log.warn("Skipping card {} - no set in payload", payload.id());
                continue;
            }
            // A card can reference a set the /sets endpoint has not published yet
            // (this happens around release day), so create a stub from the nested
            // object; the next set sync fills in the rest.
            CardSet set = sets.findById(payload.set().id()).orElseGet(() -> {
                CardSet stub = new CardSet(payload.set().id());
                stub.setName(payload.set().name() != null ? payload.set().name() : payload.set().id());
                stub.setSeries(payload.set().series());
                stub.setReleaseDate(parseDate(payload.set().releaseDate()));
                return sets.save(stub);
            });

            Card card = cards.findById(payload.id()).orElseGet(() -> new Card(payload.id()));
            card.setSet(set);
            card.setName(payload.name());
            card.setNumber(payload.number());
            card.setRarity(payload.rarity());
            card.setSupertype(payload.supertype());
            card.setSubtypes(payload.subtypes() == null ? null : String.join(",", payload.subtypes()));
            card.setArtist(payload.artist());
            if (payload.images() != null) {
                card.setImageSmall(payload.images().small());
                card.setImageLarge(payload.images().large());
            }
            card.setSyncedAt(Instant.now());
            cards.save(card);

            writeTcgPlayerPrices(card, payload);
            writeCardMarketPrices(card, payload);
            written++;
        }
        return written;
    }

    private void writeTcgPlayerPrices(Card card, CardPayload payload) {
        CardPayload.TcgPlayer tcg = payload.tcgplayer();
        if (tcg == null || tcg.prices() == null) {
            return;
        }
        PriceSource source = requireSource(PriceSource.TCGPLAYER);
        LocalDate updatedOn = parseDate(tcg.updatedAt());

        for (Map.Entry<String, CardPayload.TcgPlayer.PriceBlock> entry : tcg.prices().entrySet()) {
            CardPayload.TcgPlayer.PriceBlock block = entry.getValue();
            if (block == null) {
                continue;
            }
            PrintingType printing = resolvePrinting(entry.getKey());
            CardPrice price = upsert(card, printing, source);
            price.setLow(block.low());
            price.setMid(block.mid());
            price.setHigh(block.high());
            price.setMarket(block.market());
            price.setDirectLow(block.directLow());
            price.setSourceUpdatedOn(updatedOn);
            price.setObservedAt(Instant.now());
            prices.save(price);
        }
    }

    private void writeCardMarketPrices(Card card, CardPayload payload) {
        CardPayload.CardMarket cm = payload.cardmarket();
        if (cm == null || cm.prices() == null) {
            return;
        }
        PriceSource source = requireSource(PriceSource.CARDMARKET);
        LocalDate updatedOn = parseDate(cm.updatedAt());
        CardPayload.CardMarket.Prices p = cm.prices();

        savePriceIfMeaningful(card, CARDMARKET_DEFAULT_PRINTING, source, updatedOn,
                p.averageSellPrice(), p.lowPrice(), p.trendPrice(), p.avg1(), p.avg7(), p.avg30());
        savePriceIfMeaningful(card, CARDMARKET_REVERSE_PRINTING, source, updatedOn,
                p.reverseHoloSell(), p.reverseHoloLow(), p.reverseHoloTrend(),
                p.reverseHoloAvg1(), p.reverseHoloAvg7(), p.reverseHoloAvg30());
    }

    /**
     * Cardmarket reports 0.0 rather than null for figures it has no data for (a
     * non-reverse-holo card still carries a full reverseHolo* block of zeroes).
     * Storing those as real prices would drag every average toward zero, so a block
     * with no positive number in it is dropped entirely.
     */
    private void savePriceIfMeaningful(Card card, String printingCode, PriceSource source, LocalDate updatedOn,
                                       BigDecimal market, BigDecimal low, BigDecimal trend,
                                       BigDecimal avg1, BigDecimal avg7, BigDecimal avg30) {
        if (!anyPositive(market, low, trend, avg1, avg7, avg30)) {
            return;
        }
        CardPrice price = upsert(card, resolvePrinting(printingCode), source);
        price.setMarket(positiveOrNull(market));
        price.setLow(positiveOrNull(low));
        price.setTrend(positiveOrNull(trend));
        price.setAvg1(positiveOrNull(avg1));
        price.setAvg7(positiveOrNull(avg7));
        price.setAvg30(positiveOrNull(avg30));
        price.setSourceUpdatedOn(updatedOn);
        price.setObservedAt(Instant.now());
        prices.save(price);
    }

    private CardPrice upsert(Card card, PrintingType printing, PriceSource source) {
        CardPriceId id = new CardPriceId(card.getId(), printing.getCode(), source.getCode());
        return prices.findById(id).orElseGet(() -> new CardPrice(card, printing, source));
    }

    /**
     * Returns the lookup row for a printing key, creating it if pokemontcg.io has
     * invented a new variant. Registering beats rejecting here: the vocabulary belongs
     * to an external API, and a sync that dies on an unrecognised holo variant is
     * worse than one that files it under a generated label we can rename later.
     */
    private PrintingType resolvePrinting(String code) {
        return printingTypes.findById(code).orElseGet(() -> {
            log.info("Registering previously unseen printing type '{}'", code);
            return printingTypes.save(new PrintingType(code, humanize(code), 900, BigDecimal.ONE));
        });
    }

    private PriceSource requireSource(String code) {
        return priceSources.findById(code)
                .orElseThrow(() -> new CatalogSyncException("Missing price_source row: " + code));
    }

    /** "1stEditionHolofoil" -> "1st Edition Holofoil". */
    private static String humanize(String camelCase) {
        String spaced = camelCase.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
        return spaced.substring(0, 1).toUpperCase() + spaced.substring(1);
    }

    private static boolean anyPositive(BigDecimal... values) {
        for (BigDecimal v : values) {
            if (v != null && v.signum() > 0) {
                return true;
            }
        }
        return false;
    }

    private static BigDecimal positiveOrNull(BigDecimal value) {
        return value != null && value.signum() > 0 ? value : null;
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw, UPSTREAM_DATE);
        } catch (DateTimeParseException e) {
            try {
                return LocalDate.parse(raw);
            } catch (DateTimeParseException ignored) {
                log.debug("Unparseable upstream date '{}'", raw);
                return null;
            }
        }
    }
}
