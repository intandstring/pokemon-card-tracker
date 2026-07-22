-- What the collector actually owns, plus the condition grades used to value it.

-- ---------------------------------------------------------------------------
-- Lookup: card condition
-- ---------------------------------------------------------------------------

-- Multipliers follow TCGplayer's conventional grading spread. They matter because
-- upstream market prices describe Near Mint copies: a played copy of the same card is
-- the same row in `card`, but not the same money. Tune these with a new migration
-- rather than a code change.
create table card_condition (
    code             text primary key,
    label            text        not null,
    abbreviation     text        not null,
    -- Fraction of the Near Mint market price a copy in this grade is worth.
    value_multiplier numeric(4,3) not null,
    sort_order       integer     not null default 100,
    is_default       boolean     not null default false
);

insert into card_condition (code, label, abbreviation, value_multiplier, sort_order, is_default) values
    ('NEAR_MINT',      'Near Mint',       'NM',  1.000, 10, true),
    ('LIGHTLY_PLAYED', 'Lightly Played',  'LP',  0.850, 20, false),
    ('MODERATELY_PLAYED', 'Moderately Played', 'MP', 0.700, 30, false),
    ('HEAVILY_PLAYED', 'Heavily Played',  'HP',  0.500, 40, false),
    ('DAMAGED',        'Damaged',         'DMG', 0.350, 50, false);

-- Exactly one default, enforced rather than assumed: the add-card form picks it, and
-- two defaults would make that choice arbitrary.
create unique index idx_card_condition_single_default
    on card_condition ((true)) where is_default;

-- ---------------------------------------------------------------------------
-- Holdings
-- ---------------------------------------------------------------------------

-- One row per acquisition ("lot"), not per card. Buying the same card twice at
-- different prices is two rows, which is what makes cost basis meaningful — collapsing
-- them into a single quantity would destroy the purchase history the portfolio's
-- gain/loss depends on.
create table holding (
    id             bigint generated always as identity primary key,
    card_id        text        not null references card (id) on delete restrict,
    printing_code  text        not null references printing_type (code),
    condition_code text        not null references card_condition (code),

    quantity       integer     not null,
    -- Per-copy price paid, in USD, matching the TCGplayer valuation source. Nullable:
    -- pulled from a booster or traded for, a card genuinely has no purchase price, and
    -- recording 0 would overstate every gain.
    acquired_price numeric(12,2),
    acquired_date  date,
    notes          text,

    created_at     timestamptz not null default now(),
    updated_at     timestamptz not null default now(),

    constraint holding_quantity_positive check (quantity > 0),
    constraint holding_acquired_price_non_negative
        check (acquired_price is null or acquired_price >= 0)
);

create index idx_holding_card_id on holding (card_id);
create index idx_holding_printing on holding (card_id, printing_code);
