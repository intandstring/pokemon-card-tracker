# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

A Pokémon TCG collection tracker with two jobs: value what you own, and surface cards
that look cheap now and may not stay that way. Built in phases (see
`docs/IMPLEMENTATION_PLAN.md`): Spring Boot + PostgreSQL backend, React frontend,
packaged as two Docker containers (postgres + app). Spring Boot serves the built React
bundle as static resources.

## Stack (fixed decisions — do not substitute)

- **Backend:** Java 21, Spring Boot 4.1, Spring Data JPA, Spring Web MVC, Maven
  (wrapper: `./mvnw`). Note Boot 4's modular starter naming: `spring-boot-starter-webmvc`,
  `spring-boot-starter-flyway`, and per-module test starters (`spring-boot-starter-webmvc-test`).
  Boot's parent does **not** manage Testcontainers — its BOM is imported explicitly, and
  2.x is required (1.x's docker-java gets a 400 from Docker 29's `/info`). The 2.x
  artifacts are `testcontainers-postgresql` / `testcontainers-junit-jupiter`, not the
  1.x `postgresql` / `junit-jupiter`.
- **Database:** PostgreSQL 16; **all** schema changes go through Flyway — never modify
  schema outside Flyway. Hibernate runs `ddl-auto=validate` so a drifted entity fails
  startup rather than silently disagreeing with the tables.
- **Frontend:** React 19 + TypeScript + Vite, TanStack Query, Tailwind CSS v4 (via
  `@tailwindcss/vite`, configured in `src/index.css` with `@theme` — there is no
  `tailwind.config.js`), Recharts, oxlint.
- **Infra:** Docker Compose (`postgres` + `app`); multi-stage Dockerfile builds the
  frontend and copies `dist/` into Spring's static resources. Postgres data lives in the
  **external** volume `pokemon-tracker-pgdata`, created once via `docker volume create`
  and immune to `docker compose down -v`. Losing it means restarting the price history
  from zero, which is the one genuinely unrecoverable loss in this project.
- **API style:** REST, JSON, DTOs separate from entities.

## Commands

- **Backend (from `backend/`):** `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`
  — run against local Postgres; `./mvnw test` — run tests; `./mvnw test -Dtest=ClassName`
  — a single class.
- **Frontend (from `frontend/`):** `npm run dev` — Vite on **:5174** (not the default
  5173, to avoid colliding with other projects; `strictPort` is on so a clash fails loudly
  rather than silently moving) with `/api` proxied to :8080; `npm run build`; `npm run lint`.
- **Full stack:** `docker compose up --build`.
- **Tests need Docker.** They run against a real Postgres via Testcontainers, because the
  schema is Flyway-owned and Postgres-specific; an in-memory stand-in would be testing a
  different database than the one that ships.

## Architecture principles

1. **Module isolation.** Each feature is its own package under `com.pokedex.<module>`
   (`catalog`, `collection`, `pricing`, `signals`, `watchlist`) holding its controller,
   service, repository, entities and DTOs. No cross-module imports except through
   `com.pokedex.core`.
2. **Flyway namespacing.** Migrations are `V<n>__<module>_<description>.sql`, one module
   per file, in `backend/src/main/resources/db/migration`. Never edit an applied
   migration — add a new versioned file.
3. **Typed contracts.** TypeScript interfaces in `frontend/src/api/types/` mirror backend
   DTOs exactly, and change in the same commit as the DTO. Every endpoint gets a matching
   type and a TanStack Query hook in `frontend/src/api/`.
4. **Enums live in the database, not in code.** Closed value sets (printing type, price
   source, condition, holding status) are lookup tables with a `code` primary key. Domain
   tables reference them by foreign key and the frontend fetches them from `/api/lookups/*`.
   Do not add Java enums or hardcoded TS unions for these — adding a value is an `INSERT`
   in a new migration, not a code change. Codes the app branches on are named constants
   (`PriceSource.TCGPLAYER`); other rows are free to come and go.
   - **Exception, and it matters:** `printing_type` is populated from an external API's
     open-ended vocabulary. `CatalogPageWriter.resolvePrinting` *registers* unknown codes
     instead of rejecting them, because a sync that dies on an unrecognised holo variant
     is worse than one that files it under a generated label.
5. **One price table for "now", one for "history".** `card_price` holds only the latest
   observation per (card, printing, source) so portfolio totals are an indexed join, never
   a scan. Historical series live in the append-only `price_snapshot` (Phase 3). Never
   mutate a snapshot row.
6. **Upstream data is untrusted and incomplete.** Every ingest path tolerates nulls,
   unknown fields (`@JsonIgnoreProperties(ignoreUnknown = true)` everywhere), and partial
   failure. Two rules learned the hard way:
   - pokemontcg.io returns **0.0, not null**, for figures it has no data for — a normal
     card still carries a full `reverseHolo*` block of zeroes. Storing those as real prices
     would drag every average toward zero and invent a crash that never happened. Filter
     non-positive values out at the boundary.
   - It also answers **500 intermittently** (most often without an API key) for a page that
     succeeds moments later. `PokemonTcgClient.streamAllCards` retries with backoff, then
     *skips* the page and reports it rather than aborting the crawl. All writes are
     upserts, so re-running the sync fills the gaps.

## Conventions

- DTOs only at the API boundary; JPA entities are never serialized directly.
- Spring profiles: `local` (Vite dev server + proxy, scheduled syncs off), `docker`, `test`.
- Money is `BigDecimal` end to end. Compare with `isEqualByComparingTo`, never `equals`.
- A missing price renders as an em dash or "Unpriced", never `$0.00` — "no listings" and
  "worthless" are different facts about a card. The same rule governs `acquired_price`:
  null means "no purchase price recorded" (a pack pull, a trade), and storing 0 there
  would report the card's whole value as profit.
- **Never mix a partial figure with a total one.** Portfolio gain is computed only across
  holdings that have *both* a cost basis and a market price, and `comparableMarketValue`
  is reported alongside so the UI can say what was excluded. Subtracting a partial cost
  basis from a full market value silently inflates gains, which is the kind of wrong
  number a collector would believe.
- **Tests reset the database in `PostgresTestBase`, not per class.** Per-class
  `deleteAll()` is order-dependent: a collection test leaving a holding behind made a
  catalog test's cleanup fail on a foreign key it knew nothing about.
- Layout: any table needs `min-w-0` on its flex/grid parent plus an inner
  `overflow-x-auto`. Grid and flex items default to `min-width: auto`, so without both
  the table widens the page instead of scrolling inside itself.

## The signal engine — read before touching it

The rules below are not stylistic. Each one exists because breaking it produced a board
that looked confident and was wrong.

- **"Not computable" is not zero.** A component that cannot be computed returns
  `ComponentScore.notComputable()` and is *excluded* from the weighted average, which is
  then renormalised. Missing evidence lowers **confidence**, never the score. Scoring
  absent data as 0 makes every young card look terrible; scoring it 50 makes it look
  averagely promising. Both are lies.
- **Window statistics must be earned.** `MetricsService` gates every aggregate on a
  minimum number of distinct days (`MIN_DAYS_SHORT/MEDIUM/LONG`). Without that gate, day
  one gives each card a 180-day "peak" equal to today's price, so the discount component
  reports a decisive "0% off its high" and momentum a decisive "flat" — three components
  firing with authority off a single row.
- **Distrust Cardmarket's rolling averages in the tail.** They are a genuine day-one
  signal, but on thin cards they are noise: a 31-cent Buizel reports a 7-day average five
  times its 30-day. `MomentumScorer` abstains outside a 0.5x–2.0x band (the catalogue's
  own p99 is 2.12). Our own moving averages get no such treatment — those are
  measurements we took.
- **Every component scores in the same direction** (higher = more interesting), including
  the risk ones: `liquidity` scores *high* for a tight market rather than scoring high for
  danger and being subtracted. No sign-flips to get wrong.
- **Weights live in `signal_weight`, not in code.** Tuning is an `UPDATE`.
- **Adding a component is one class plus one row.** `SignalScorer` iterates whatever
  `SignalComponent` beans exist; it never names them.
- **Scorers are unit-tested against synthetic series** with known shapes — a steady
  decline, a V-shaped reversal, a collapse, a flat noisy line. Real market data cannot
  check this logic for months. `SignalInputs` is the test builder.
- **The UI never says "buy".** The board is "Worth a look", every card shows its component
  breakdown, uncomputed components render as an explanation rather than an empty bar, and
  the confidence badge is prominent.

## Optional filters in native SQL need explicit casts

Postgres cannot infer a type for a bare null bind parameter. `:setId is null` fails with
"could not determine data type" the moment the filter is omitted — which is the default
request. Write `cast(:setId as text) is null`. The JPQL equivalent of this trap bit the
card search (`lower(:name)` → "function lower(bytea) does not exist"), which is why that
query uses an empty-string sentinel instead.

## Charts

- **Never fabricate history.** Cardmarket's `avg7`/`avg30` are averages, not the price on
  a given past day; expanding them into daily points would fake the exact data the signal
  engine exists to read. `price_snapshot` contains observations only.
- Colours come from `frontend/src/components/charts/chartTheme.ts` — a fixed categorical
  order assigned by index and **never cycled**, so a printing keeps its colour as other
  series come and go. The four slots were validated against this app's chart surface
  (`#1a1d24`): lightness band, chroma floor, ≥3:1 contrast, and worst adjacent pair
  ΔE 8.4 under protanopia / 19.8 normal vision. Re-run the validator before changing them.
- Series colours are distinct from `gain`/`loss`, which mean direction of money. A series
  must never borrow them.
- `isAnimationActive={false}` on every mark. When the browser throttles rAF (background
  tab, reduced motion) a draw-on animation freezes part-drawn and the chart reads as empty.
- Charts are lazily imported via `components/charts/index.tsx`. Recharts is larger than
  the rest of the app combined; behind that boundary it is a separate chunk.
- One shared y-axis, always. Two scales let any two shapes be posed into whatever
  relationship the eye wants to see.
- Commit at the end of each phase with the message `Phase N: <summary>`.

## The signal engine (Phase 4) — read before touching it

The opportunity board ranks cards by a composite of independently-scored components
(discount from peak, momentum reversal, relative strength vs set, supply-cycle position,
volatility penalty, scarcity). Non-negotiable design rules:

- **Weights live in a database table, not in code**, so tuning does not require a deploy.
- **Every component's contribution is shown to the user.** The board is a transparent
  score, not an oracle; a card is never labelled a "buy".
- **Confidence is driven by how much history actually backs the call.** With three days of
  data the UI says so loudly rather than drawing a trendline through nothing.
- **Scorers are unit-tested against synthetic price series** with known shapes (steady
  decline, V-shaped reversal, flat noise). This is the part most likely to be subtly wrong
  and the part real data cannot check until months have passed.
