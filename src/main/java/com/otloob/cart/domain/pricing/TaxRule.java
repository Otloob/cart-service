package com.otloob.cart.domain.pricing;

/** One row of tax_rule. rateBp: 1400 = 14%. */
public record TaxRule(TaxCategory category, int rateBp) {
    public TaxRule {
        if (category == null) throw new IllegalArgumentException("category is required");
        if (rateBp < 0 || rateBp > 10_000) throw new IllegalArgumentException("rateBp out of range: " + rateBp);
    }
}
