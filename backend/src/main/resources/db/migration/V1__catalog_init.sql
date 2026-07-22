-- Card reference data synced from pokemontcg.io, plus the "current price" table
-- that the collection valuation reads. Historical price series arrive in a later
-- migration (price_snapshot); card_price only ever holds the latest observation so
-- portfolio totals never have to scan history.

-- ---------------------------------------------------------------------------
-- Lookups
-- ---------------------------------------------------------------------------

-- Printing variants as pokemontcg.io names them (the keys of tcgplayer.prices).
-- Seeded with every variant seen in the wild; the sync auto-registers anything new
-- rather than failing, because this vocabulary is owned by an external API.
create table printing_type (
    code            text primary key,
    label           text        not null,
    sort_order      integer     not null default 100,
    -- Mild multiplier used later by the scarcity component of the signal engine.
    scarcity_weight numeric(4,2) not null default 1.00
);

insert into printing_type (code, label, sort_order, scarcity_weight) values
    ('normal',              'Normal',                10, 1.00),
    ('holofoil',            'Holofoil',              20, 1.15),
    ('reverseHolofoil',     'Reverse Holofoil',      30, 1.10),
    ('1stEditionNormal',    '1st Edition',           40, 1.50),
    ('1stEditionHolofoil',  '1st Edition Holofoil',  50, 1.75),
    ('1stEdition',          '1st Edition',           60, 1.50),
    ('unlimited',           'Unlimited',             70, 1.00),
    ('unlimitedHolofoil',   'Unlimited Holofoil',    80, 1.05);

-- Where a price came from. TCGplayer is USD and printing-specific, so it is the
-- valuation source. Cardmarket is EUR and carries rolling averages (avg1/7/30)
-- that give the momentum signal something to work with on day one.
create table price_source (
    code       text primary key,
    label      text    not null,
    currency   text    not null,
    -- True when this source reports a separate price per printing variant.
    per_printing boolean not null default true,
    sort_order integer not null default 100
);

insert into price_source (code, label, currency, per_printing, sort_order) values
    ('tcgplayer',  'TCGplayer',  'USD', true,  10),
    ('cardmarket', 'Cardmarket', 'EUR', false, 20);

-- ---------------------------------------------------------------------------
-- Catalog
-- ---------------------------------------------------------------------------

create table card_set (
    id            text primary key,          -- pokemontcg.io set id, e.g. 'gym2'
    name          text not null,
    series        text,
    printed_total integer,
    total         integer,
    release_date  date,
    symbol_url    text,
    logo_url      text,
    synced_at     timestamptz not null default now()
);

create index idx_card_set_release_date on card_set (release_date);

create table card (
    id          text primary key,            -- pokemontcg.io card id, e.g. 'gym2-2'
    set_id      text not null references card_set (id) on delete cascade,
    name        text not null,
    number      text,
    rarity      text,
    supertype   text,
    subtypes    text,                        -- comma-joined; display only
    artist      text,
    image_small text,
    image_large text,
    synced_at   timestamptz not null default now()
);

-- Search is "name contains", case-insensitive, so index the lowered name.
create index idx_card_name_lower on card (lower(name));
create index idx_card_set_id on card (set_id);
create index idx_card_rarity on card (rarity);

-- ---------------------------------------------------------------------------
-- Latest observed prices
-- ---------------------------------------------------------------------------

create table card_price (
    card_id           text not null references card (id) on delete cascade,
    printing_code     text not null references printing_type (code),
    source_code       text not null references price_source (code),

    -- TCGplayer shape
    low               numeric(12,2),
    mid               numeric(12,2),
    high              numeric(12,2),
    market            numeric(12,2),
    direct_low        numeric(12,2),

    -- Cardmarket shape: rolling averages are the day-one momentum input
    trend             numeric(12,2),
    avg1              numeric(12,2),
    avg7              numeric(12,2),
    avg30             numeric(12,2),

    -- The date the *source* says it last repriced, not when we fetched it.
    source_updated_on date,
    observed_at       timestamptz not null default now(),

    primary key (card_id, printing_code, source_code)
);

create index idx_card_price_market on card_price (source_code, market desc);
