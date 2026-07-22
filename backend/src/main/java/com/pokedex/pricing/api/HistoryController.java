package com.pokedex.pricing.api;

import com.pokedex.core.lookup.PriceSource;
import com.pokedex.pricing.PriceSnapshotService;
import com.pokedex.pricing.api.HistoryDtos.CardHistoryDto;
import com.pokedex.pricing.api.HistoryDtos.PortfolioHistoryDto;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
public class HistoryController {

    private final HistoryService service;
    private final PriceSnapshotService snapshots;

    public HistoryController(HistoryService service, PriceSnapshotService snapshots) {
        this.service = service;
        this.snapshots = snapshots;
    }

    @GetMapping("/api/cards/{id}/history")
    public CardHistoryDto cardHistory(@PathVariable String id,
                                      @RequestParam(defaultValue = PriceSource.TCGPLAYER) String source,
                                      @RequestParam(defaultValue = "90") int days) {
        return service.cardHistory(id, source, days);
    }

    @GetMapping("/api/portfolio/history")
    public PortfolioHistoryDto portfolioHistory(@RequestParam(defaultValue = "90") int days) {
        return service.portfolioHistory(days);
    }

    /**
     * Records today from the prices already stored, without re-crawling upstream.
     *
     * <p>Deliberately not the full nightly job: that refreshes ~20,000 cards first and
     * takes around half an hour, which is not something a button press should trigger.
     * The nightly run keeps prices fresh; this just captures what is currently known,
     * so the first day of history need not wait for 2am. Idempotent — calling it again
     * overwrites today rather than duplicating it.
     */
    @PostMapping("/api/portfolio/snapshot")
    public ResponseEntity<Map<String, Object>> captureNow() {
        int rows = snapshots.captureAll(LocalDate.now());
        return ResponseEntity.accepted().body(Map.of("pricesCaptured", rows));
    }
}
