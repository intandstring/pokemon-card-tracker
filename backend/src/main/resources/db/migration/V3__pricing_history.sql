-- Append-only price history. Everything the trend engine will read comes from here,
-- so rows are written once per day per (card, printing, source) and never mutated
-- afterwards except by a same-day re-run.

create table price_snapshot (
    card_id           text not null references card (id) on delete cascade,
    printing_code     text not null references printing_type (code),
    source_code       text not null references price_source (code),
    -- The day we observed it, not the day the source repriced. source_updated_on
    -- keeps the latter, because a source that goes stale for a week would otherwise
    -- look like a week of flat prices rather than a week of no data.
    captured_on       date not null,

    low               numeric(12,2),
    mid               numeric(12,2),
    high              numeric(12,2),
    market            numeric(12,2),
    direct_low        numeric(12,2),

    -- Cardmarket's rolling averages, stored as observed. These are genuine data and
    -- the momentum signal reads them directly; they are NOT expanded into synthetic
    -- daily points, because an average over 7 days is not the price 7 days ago.
    trend             numeric(12,2),
    avg1              numeric(12,2),
    avg7              numeric(12,2),
    avg30             numeric(12,2),

    source_updated_on date,

    primary key (card_id, printing_code, source_code, captured_on)
);

-- The access pattern is "this card's series, newest first".
create index idx_price_snapshot_card_date on price_snapshot (card_id, captured_on desc);
-- And "everything captured on day X", for the nightly metrics recompute.
create index idx_price_snapshot_date on price_snapshot (captured_on);

-- What the collection was actually worth on a given day, with the holdings held that
-- day. Deliberately a stored fact rather than something recomputed later: replaying
-- today's holdings against old prices answers "what would my current collection have
-- been worth", which is a different and much more flattering question than "what was
-- my collection worth" — it silently assumes you always owned your best cards.
create table portfolio_snapshot (
    captured_on             date primary key,
    market_value            numeric(14,2) not null,
    cost_basis              numeric(14,2) not null,
    -- Market value of only those holdings that also carry a cost basis, so the stored
    -- gain stays comparable the same way the live summary does.
    comparable_market_value numeric(14,2) not null,
    total_copies            integer not null,
    distinct_cards          integer not null,
    holding_count           integer not null,
    unpriced_holdings       integer not null,
    created_at              timestamptz not null default now()
);
