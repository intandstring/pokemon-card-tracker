-- The opportunity engine: tunable weights, derived per-card metrics, and a watchlist.

-- ---------------------------------------------------------------------------
-- Weights
-- ---------------------------------------------------------------------------

-- Weights live here, not in code, so tuning the engine is an UPDATE rather than a
-- deploy. Phase 5 grades past calls and adjusts these against what actually happened;
-- until then they are explicitly guesses, and the UI says so.
create table signal_weight (
    code        text primary key,
    label       text         not null,
    weight      numeric(5,3) not null,
    enabled     boolean      not null default true,
    sort_order  integer      not null default 100,
    description text,
    constraint signal_weight_non_negative check (weight >= 0)
);

insert into signal_weight (code, label, weight, sort_order, description) values
    ('discount_from_peak', 'Discount from peak', 0.250, 10,
     'How far below its own recent high the card is trading. A card well off its peak that has stopped falling is the classic setup.'),
    ('momentum',           'Momentum',           0.250, 20,
     'Short-term average versus long-term, plus the direction of the recent trend. Looks for a decline that has turned.'),
    ('relative_strength',  'Set relative strength', 0.150, 30,
     'Whether the card is falling on its own or with its whole set. A card-specific slide is a reason to stay away; a depressed set can be a cycle.'),
    ('supply_cycle',       'Supply cycle',       0.150, 40,
     'Where the set sits in its print-run life. Sets 12-30 months past release have historically stopped being opened in volume.'),
    ('liquidity',          'Liquidity',          0.100, 50,
     'How tight the bid/ask spread is. A wide spread means the quoted price is noise, so this drags a thin card down the board.'),
    ('scarcity',           'Scarcity',           0.100, 60,
     'Rarity and printing variant. A mild tilt toward cards that were scarce when printed.');

-- ---------------------------------------------------------------------------
-- Derived metrics
-- ---------------------------------------------------------------------------

-- Fully derivable from price_snapshot and safe to recompute from scratch at any time.
-- Recomputed nightly after the snapshot lands.
create table card_metrics (
    card_id           text not null references card (id) on delete cascade,
    printing_code     text not null references printing_type (code),
    source_code       text not null references price_source (code),
    computed_on       date not null,

    current_price     numeric(12,2),
    peak_90           numeric(12,2),
    peak_180          numeric(12,2),
    ma7               numeric(12,2),
    ma30              numeric(12,2),
    ma90              numeric(12,2),
    -- Percent change per day, from a least-squares fit over the window.
    slope_30          numeric(12,6),
    slope_90          numeric(12,6),
    -- Coefficient of variation: stddev over mean, so it compares across price levels.
    volatility        numeric(12,6),
    spread_ratio      numeric(12,6),

    -- How many distinct days actually back these numbers. Drives confidence, and is
    -- the difference between a trend and a pair of dots.
    observed_days     integer not null default 0,

    composite_score   numeric(6,2),
    confidence        text    not null default 'NONE',
    -- Per-component breakdown, so the UI can show its working rather than a verdict.
    -- A null component means "not computable yet", which is different from scoring 0.
    components        jsonb,

    primary key (card_id, printing_code, source_code)
);

create index idx_card_metrics_score on card_metrics (composite_score desc nulls last);
create index idx_card_metrics_price on card_metrics (current_price);

-- ---------------------------------------------------------------------------
-- Watchlist
-- ---------------------------------------------------------------------------

create table watchlist_item (
    id            bigint generated always as identity primary key,
    card_id       text not null references card (id) on delete cascade,
    printing_code text not null references printing_type (code),
    note          text,
    target_price  numeric(12,2),
    created_at    timestamptz not null default now(),
    -- One entry per card and printing; quantity is a collection concept, not a
    -- watchlist one.
    unique (card_id, printing_code)
);

create index idx_watchlist_card on watchlist_item (card_id);
