-- V1: pricing rule tables (lean MVP version: Egypt only, one city, EGP).
-- Source: Otloob-System-Design.pdf (v1), cart-service "4. Data model" -> Pricing rules.
-- Columns from v1 that the MVP does not use yet (country_code, city_id, inclusive,
-- valid_from/valid_to, amount) are left out on purpose; add them later in a new V<n> file.
-- Money = BIGINT minor units (piasters, 15 EGP = 1500). Rates = INT basis points (1% = 100).

-- How much tax, on which part of the bill. One row per category.
CREATE TABLE tax_rule (
    id        UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    category  VARCHAR(16) NOT NULL UNIQUE,   -- FOOD, DELIVERY or SERVICE
    rate_bp   INT         NOT NULL,          -- 1400 = 14%

    CONSTRAINT ck_tax_rule_category CHECK (category IN ('FOOD', 'DELIVERY', 'SERVICE')),
    CONSTRAINT ck_tax_rule_rate     CHECK (rate_bp BETWEEN 0 AND 10000)
);

-- Extra fees. One row per fee type.
--   SERVICE:     fee = min(cap, subtotal * percent_bp)
--   SMALL_ORDER: fee = subtotal < threshold ? min(cap, threshold - subtotal) : 0
CREATE TABLE fee_rule (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    type        VARCHAR(16) NOT NULL UNIQUE,  -- SERVICE or SMALL_ORDER
    percent_bp  INT         NULL,             -- used by SERVICE
    threshold   BIGINT      NULL,             -- used by SMALL_ORDER (minor units)
    cap         BIGINT      NULL,             -- maximum fee (minor units)

    CONSTRAINT ck_fee_rule_type    CHECK (type IN ('SERVICE', 'SMALL_ORDER')),
    CONSTRAINT ck_fee_rule_non_neg CHECK (
        (percent_bp IS NULL OR percent_bp BETWEEN 0 AND 10000) AND
        (threshold  IS NULL OR threshold  >= 0) AND
        (cap        IS NULL OR cap        >= 0)
    )
);

-- Delivery fee by distance. One row per distance range.
CREATE TABLE delivery_fee_tier (
    id      UUID   PRIMARY KEY DEFAULT gen_random_uuid(),
    from_m  INT    NOT NULL UNIQUE,   -- start of range in meters (inclusive)
    to_m    INT    NOT NULL,          -- end of range in meters (exclusive)
    fee     BIGINT NOT NULL,          -- minor units

    CONSTRAINT ck_delivery_fee_tier_range CHECK (from_m >= 0 AND to_m > from_m),
    CONSTRAINT ck_delivery_fee_tier_fee   CHECK (fee >= 0)
);
