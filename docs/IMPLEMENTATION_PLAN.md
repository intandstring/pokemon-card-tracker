# Pokémon Card Portfolio & Trend Tracker

## Context

Alex collects tradable Pokémon cards and wants two things a spreadsheet can't give:

1. **Portfolio tracking** — what the collection is worth right now, what it cost, and how the value moves over time.
2. **Opportunity spotting** — surfacing cards that are currently cheap but showing signs they could appreciate over the next few months to a year.

Nothing can see the future. What this app *can* do is make the shape of the market legible: keep an honest price history, compute transparent momentum/valuation signals from it, rank cards by those signals, and — crucially — score its own past calls so the signals can be tuned rather than trusted blindly. Every "opportunity" is presented with its component scores visible, never as an oracle.

**Decisions made with the user:** standalone project at `~/Documents/projects/pokemon-card-tracker`; Spring Boot + React stack matching `personal-dashboard`; free data sources only; manual search-and-add for collection entry.

## Data source research (already verified)

`https://api.pokemontcg.io/v2/cards` — live, free, no key required (a free key raises the limit from ~1k to ~20k requests/day; get one at dev.pokemontcg.io). Confirmed working against `?q=name:charizard&pageSize=1` on 2026-07-22:

- Full card metadata: name, set, number, rarity, images, artist.
- `tcgplayer.prices` — per-printing (`1stEditionHolofoil`, `unlimitedHolofoil`, `normal`, `reverseHolofoil`, …) with `low`/`mid`/`high`/`market`/`directLow`. Stamped `updatedAt` **daily** (returned 2026/07/21).
- `cardmarket.prices` — `averageSellPrice`, `trendPrice`, `lowPrice`, and **`avg1` / `avg7` / `avg30`** (1-, 7-, and 30-day rolling averages), refreshed monthly-to-weekly.

That `avg1`/`avg7`/`avg30` triplet is the key unlock: it yields real momentum signals **on day one**, before we've accumulated any history of our own. Long-horizon charts and backtesting then build up from our own daily snapshots.

**Honest limitation to design around:** we get one price point per day per card, no sale volume, no graded (PSA/BGS) prices. The signal engine must not pretend otherwise — thin/illiquid cards get flagged, not ranked.

## Architecture

Mirrors `personal-dashboard` conventions (see its `CLAUDE.md`) so patterns transfer:

- **Backend:** Java 21, Spring Boot 4.x, Spring Data JPA, Maven wrapper. Packages under `com.pokedex.*`: `core` (shared), `catalog` (card reference data + sync), `collection` (holdings), `pricing` (snapshots + history), `signals` (trend engine), `watchlist`.
- **DB:** PostgreSQL 16, **all** schema via Flyway (`V<n>__<module>_<desc>.sql`). External Docker volume `pokemon-tracker-pgdata` so `docker compose down -v` can't destroy data.
- **Frontend:** React 18 + TS + Vite, TanStack Query, Tailwind, shadcn/ui, **Recharts** for price history.
- **Infra:** multi-stage Dockerfile (build React → copy `dist/` into Spring static resources), `docker compose up --build` for postgres + app.
- **API:** REST/JSON, DTOs distinct from entities.
- Closed value sets (card condition, printing type, holding status) live as **lookup tables**, not Java enums — same rule as personal-dashboard.

### Schema sketch

| table | purpose |
|---|---|
| `card` | catalog: `id` (pokemontcg id, e.g. `gym2-2`), name, set, number, rarity, image URLs, artist |
| `card_set` | set metadata: name, series, release date, total cards |
| `printing_type` | lookup: `normal`, `holofoil`, `reverseHolofoil`, `1stEditionHolofoil`, … |
| `condition` | lookup: NM / LP / MP / HP / DMG, with a value multiplier |
| `holding` | what Alex owns: card + printing + condition + quantity + `acquired_price` + `acquired_date` + notes |
| `price_snapshot` | **the core table**: (card_id, printing_type, source, captured_on) → low/mid/high/market. Unique index on that tuple; partitioned-friendly, indexed on `(card_id, captured_on DESC)` |
| `card_metrics` | derived per card+printing, recomputed nightly: MAs, slope, volatility, drawdown-from-peak, component scores, composite score |
| `watchlist_item` | cards Alex is tracking but doesn't own |
| `signal_event` | every time a card enters the opportunity board — records the price and scores **at that moment**, so we can grade the call later |

`price_snapshot` is append-only and never edited. `card_metrics` is fully derivable and safe to recompute from scratch.

## The trend/opportunity engine

The heart of the request. A **transparent composite score**, not a black box — every card on the board shows its component breakdown so Alex can judge the reasoning, not just the number.

**Components** (each normalized 0–100, weights configurable in a DB table, not hardcoded):

1. **Discount from peak** — current market vs its own trailing 90/180-day high. A card 40% off its peak that has *stopped* falling is the classic setup.
2. **Momentum reversal** — `avg7` vs `avg30` (Cardmarket, available day one) plus, once we have history, the slope of a linear regression over the trailing 30 days compared to the trailing 90. Inflection from negative to positive is what we're hunting.
3. **Relative strength vs its set** — is this card falling while its set rises (card-specific problem, avoid) or is the whole set depressed (potentially a cycle, interesting)?
4. **Supply-cycle position** — sets stop being printed; derived from `card_set.release_date`, cards from sets 12–30 months past release sit in the historical sweet spot for supply drying up.
5. **Volatility / liquidity penalty** — wide `low`↔`high` spread or an erratic series means the "price" is noise. This **subtracts**; illiquid cards get flagged rather than promoted.
6. **Scarcity tier** — rarity and printing type (1st Edition, secret rares) as a mild multiplier.

**Guardrails, deliberately built in:**
- Every card on the opportunity board renders its component bars plus a plain-English sentence ("32% below its 90-day high, 7-day average turned up 5 days ago, wide bid/ask — thin market").
- A **confidence** rating driven by how much history actually backs the call. With 3 days of data the app says so, loudly, instead of drawing a trendline through nothing.
- No card is ever labeled a "buy". The board is titled *Worth a look*, and copy stays descriptive.

**Phase 5 closes the loop:** `signal_event` rows are scored at +30/+90/+180 days against what actually happened, producing a hit-rate page. That's what turns weights from guesswork into something tuned against reality — and it's why `signal_event` snapshots the scores at emission time rather than recomputing them later.

## Implementation phases

Each phase ends in a working app and a commit (`Phase N: <summary>`).

**Phase 1 — Scaffold + catalog** (`catalog`)
Spring Boot + Vite skeleton, Docker Compose, Flyway V1 (sets, cards, lookups). `PokemonTcgClient` (Spring `RestClient`, rate-limit aware, optional API key from env). `CatalogSyncService` pages the full catalog (250/page, ~130 requests) into `card`/`card_set`; runs on demand via `POST /api/catalog/sync` and weekly on a schedule. Frontend: card search page with images.

**Phase 2 — Collection + portfolio value** (`collection`)
`holding` CRUD, condition/printing lookups. Search-and-add flow: search → pick exact printing → set condition, quantity, price paid. Portfolio summary endpoint: total market value, total cost basis, unrealized gain/loss, per-card contribution. Frontend: collection table (container-query responsive, per personal-dashboard convention #6) + summary cards.

**Phase 3 — Price history** (`pricing`)
`price_snapshot` + Flyway migration. `PriceSnapshotJob` — a `@Scheduled` daily task capturing prices for a bounded universe: every owned card, every watchlist card, plus a curated set (market ≥ $1) so the table doesn't grow by 31k rows/day for cards nobody cares about. Idempotent: re-running for a date updates rather than duplicates. Backfill what we can from the `avg1/avg7/avg30` fields on first run. Frontend: Recharts price-history chart per card, portfolio-value-over-time chart.

**Phase 4 — Signal engine + opportunity board** (`signals`, `watchlist`)
`card_metrics` + `signal_weight` tables. `MetricsService` recomputes metrics nightly after the snapshot job. Scoring components as separate, individually unit-testable Java classes (`DiscountFromPeakScorer`, `MomentumScorer`, …) behind a `SignalComponent` interface, so adding a component is one class plus one row. `GET /api/signals/opportunities` with filters (price ceiling, set, min confidence). Watchlist CRUD. Frontend: the *Worth a look* board — ranked cards, component breakdown bars, confidence badge, sparkline.

**Phase 5 — Backtesting + alerts**
`signal_event` written whenever a card enters the board. Scoring job grades events at +30/+90/+180 days. `/api/signals/performance` → hit rate by component and by weight configuration. Frontend: performance page, plus a weight-tuning panel. Optional: email/push when an owned card moves >X% or a watchlist card enters the board.

## Critical files (created, not modified — new project)

- `backend/src/main/java/com/pokedex/catalog/PokemonTcgClient.java` — the single point of contact with the external API
- `backend/src/main/java/com/pokedex/pricing/PriceSnapshotJob.java` — daily capture; correctness here determines whether every downstream signal is trustworthy
- `backend/src/main/java/com/pokedex/signals/` — `SignalComponent` interface + one class per scorer
- `backend/src/main/resources/db/migration/V*.sql` — all schema
- `frontend/src/api/types/` — TS interfaces mirroring backend DTOs
- `CLAUDE.md` — written in Phase 1, carrying the stack decisions and conventions above

## Verification

- **Per phase:** `./mvnw test` (backend) and `npm run lint && npm run build` (frontend).
- **Phase 1:** run `POST /api/catalog/sync`, assert `card` row count is in the expected tens of thousands and spot-check `gym2-2` (Blaine's Charizard) resolves with the right set and image.
- **Phase 2:** add a known card via the UI, verify portfolio total matches hand-computed `qty × market × condition multiplier`.
- **Phase 3:** trigger the snapshot job twice in one day and assert no duplicate rows (idempotency test against the unique index); confirm the chart renders with the seeded points.
- **Phase 4:** unit-test each scorer against **synthetic** price series with known shapes — a steady decline, a V-shaped reversal, a flat noisy line — asserting the expected score direction. This is the part most likely to be subtly wrong, and synthetic series are the only way to test it before real history exists.
- **Phase 5:** replay historical snapshots through the scoring job and confirm hit-rate math against a hand-computed example.
- **End-to-end:** `docker compose up --build`, then drive the running app in the browser preview — add a card, view its chart, open the opportunity board — and screenshot the result.

## Expectations to set

The opportunity board is genuinely thin for the first few weeks. Day one it can only lean on Cardmarket's `avg1/avg7/avg30`; the discount-from-peak, regression-slope, and relative-strength components need 30–90 days of our own snapshots before they say anything meaningful, and backtesting needs longer still. The app is built to be honest about that — the confidence badge exists precisely so early output isn't mistaken for a real signal. It gets sharper the longer it runs.
