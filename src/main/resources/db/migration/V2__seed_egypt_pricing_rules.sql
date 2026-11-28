-- V2: MVP pricing rules for Egypt (values from the v1 worked example; small-order and tier values are ours).
-- VAT 14% on food, delivery and service fees.
INSERT INTO tax_rule (category, rate_bp) VALUES
    ('FOOD',     1400),
    ('DELIVERY', 1400),
    ('SERVICE',  1400);

-- Service fee 1% max 10 EGP; orders under 50 EGP pay the gap, max 15 EGP.
INSERT INTO fee_rule (type, percent_bp, threshold, cap) VALUES
    ('SERVICE',     100,  NULL, 1000),
    ('SMALL_ORDER', NULL, 5000, 1500);

-- Delivery fee by distance: 0-3 km 15 EGP, 3-6 km 25 EGP, 6-10 km 35 EGP.
INSERT INTO delivery_fee_tier (from_m, to_m, fee) VALUES
    (0,     3000, 1500),
    (3000,  6000, 2500),
    (6000, 10000, 3500);
