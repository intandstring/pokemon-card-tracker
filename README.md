# CardLedger

A Pokémon TCG collection tracker that does two things a spreadsheet can't:

1. **Values what you own** — current market value, cost basis, and how both move over time.
2. **Surfaces cards worth a second look** — ones that are cheap now and showing early signs
   of turning, scored transparently rather than pronounced upon.

Nothing here predicts the future. What it does is keep an honest price history, compute
visible signals from it, and — from Phase 5 — grade its own past calls so the scoring can
be tuned against reality instead of vibes.

## Status

| Phase | Scope | State |
| --- | --- | --- |
| 1 | Scaffold, card catalog sync, search | ✅ Done |
| 2 | Collection CRUD, portfolio value | ✅ Done |
| 3 | Daily price snapshots, history charts | ✅ Done |
| 4 | Signal engine, opportunity board | ✅ Done |
| 5 | Backtesting, alerts | Planned |

## Getting started

You need Docker, JDK 21+, and Node 22+.

```bash
cp .env.example .env          # then edit it
docker volume create pokemon-tracker-pgdata
docker compose up -d postgres
```

Then, in two terminals:

```bash
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

```bash
cd frontend && npm install && npm run dev
```

The dev server runs on **5174**, not Vite's default 5173, so it doesn't collide with
other projects.

Open http://localhost:5174 and click **Sync catalog** in the header. That pulls ~20,500
cards across 174 sets from pokemontcg.io and takes 10–15 minutes; it only needs doing
once, and a weekly job keeps it fresh afterwards. If some pages fail, the header says so
— click **Refresh** again and the gaps fill in.

For the whole stack in containers:

```bash
docker compose up --build
```

### Get an API key

Optional but recommended: a free key from [dev.pokemontcg.io](https://dev.pokemontcg.io/)
raises the request budget from ~1,000/day to ~20,000 and makes the catalog sync markedly
more reliable. Put it in `.env` as `POKEMONTCG_API_KEY`. Without one, the API
intermittently answers 500 mid-crawl — the sync survives this by skipping and reporting
the affected pages, and re-running fills the gaps, but it's friction you can avoid.

## How your collection is valued

Each holding is one **acquisition**, not a running total — buying the same card twice at
different prices makes two rows, which is what keeps cost basis meaningful.

A holding's value is `quantity × Near Mint market price × condition multiplier`, using
TCGplayer's USD price for that exact printing. Condition multipliers (NM 100%, LP 85%,
MP 70%, HP 50%, DMG 35%) live in the `card_condition` table — change them with a
migration, not a code change.

Two deliberate refusals to guess:

- **A card with no listing is "Unpriced", not $0.** It's excluded from the total rather
  than dragging it down, and the page says how many were left out.
- **Gain is only measured where you recorded what you paid.** Pack pulls and trades count
  toward what the collection is worth but not toward profit. Comparing a full market
  value against a partial cost basis would inflate your gains — so the summary reports
  the comparable subset explicitly.

## Price history

A job runs nightly at 02:00: it refreshes prices from upstream, then records the day
into an append-only table. Re-running it overwrites that day rather than duplicating
it, so a retry or a manual trigger is always safe.

Tracked cards are those priced at **$1 or above**, plus **everything you own** whatever
it's worth. That floor is `pricing.snapshot.price-floor` — lowering it tracks more bulk
and costs proportionally more disk.

Sizing from the first real capture: **~33,000 rows and ~12 MB per day**, so roughly
**4.4 GB per year**. That's fine for a local Postgres, but it's the reason the floor
exists — without it, bulk commons nobody will ever trade would dominate the table
forever.

You can capture on demand from the API, which records today from prices already stored
without re-crawling upstream:

```bash
curl -X POST http://localhost:8080/api/portfolio/snapshot
```

**No synthetic backfill.** Cardmarket ships `avg1`/`avg7`/`avg30` and it would be easy
to expand them into "prices on those days" — but a 7-day average is not the price 7 days
ago, and inventing points would poison every trend the engine later reads. History
starts the day you start capturing. The charts say how many days they actually have, and
say plainly when that's too few to mean anything.

## Worth a look

The opportunity board scores every tracked printing on six dimensions and ranks them.
Each card shows its full breakdown — read the components, not the number.

| Component | Weight | What it asks |
| --- | --- | --- |
| Discount from peak | 25% | How far below its own recent high is it? |
| Momentum | 25% | Has the decline turned? |
| Set relative strength | 15% | Is it falling alone, or with its whole set? |
| Supply cycle | 15% | Is the set out of print yet? |
| Liquidity | 10% | Can the quoted price be trusted at all? |
| Scarcity | 10% | How scarce was it when printed? |

Weights live in the `signal_weight` table — tuning them is an `UPDATE`, not a deploy.
They are currently informed guesses; Phase 5 grades past calls so they can be tuned
against what actually happened.

**What the board will not do:**

- **It never says "buy".** It describes what the numbers show and stops there.
- **A component that can't be computed says so** rather than scoring zero. Missing
  evidence lowers the *confidence* badge, never the score — "we don't know yet" and
  "we looked and it's bad" are different claims.
- **It abstains on implausible data.** Cardmarket's rolling averages are the only real
  signal available on day one, but on thin cards they're noise — a 31¢ card reporting a
  7-day average five times its 30-day. Outside a 0.5x–2.0x band the momentum component
  stands down.

Expect the board to be thin at first. Until roughly three weeks of nightly captures
accumulate, only the structural components (supply cycle, scarcity, liquidity) and
Cardmarket-derived momentum can fire, and everything is marked **low confidence** for
exactly that reason.

## Where the data comes from

[pokemontcg.io](https://pokemontcg.io) — free, no key required, covering card metadata
plus prices from two marketplaces:

- **TCGplayer** (USD), priced per printing variant. This is what the collection is valued
  at, since a 1st-edition holo and its unlimited reprint are genuinely different cards.
- **Cardmarket** (EUR), one price block per card, but carrying `avg1`/`avg7`/`avg30`
  rolling averages. Those are the reason this source is worth ingesting: they give the
  momentum signal real input from day one, before any local history has accumulated.

Prices update daily upstream. From Phase 3 the app snapshots them into an append-only
table, which is how the long-range charts and backtesting get built.

**What this data cannot tell you:** there is no sales volume and no graded (PSA/BGS)
pricing, and it's one observation per day. The signal engine is built to flag thin,
illiquid cards rather than rank them, precisely because a "price" with no volume behind
it is a number, not a market.

## Documentation

- [CLAUDE.md](CLAUDE.md) — architecture, conventions, and the hard-won rules about
  handling upstream data
- [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) — phase-by-phase plan
