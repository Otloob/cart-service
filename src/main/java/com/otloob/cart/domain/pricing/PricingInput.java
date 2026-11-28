package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

import java.util.List;

/** Everything the engine needs. promo may be null (checkout must work without a promotion). */
public record PricingInput(
        List<PricedLine> lines,
        Promo promo,
        DeliveryContext delivery,
        List<DeliveryFeeTier> deliveryTiers,
        List<TaxRule> taxRules,
        List<FeeRule> feeRules,
        Money tip) {

    public PricingInput {
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("cart has no lines");
        if (delivery == null) throw new IllegalArgumentException("delivery is required");
        lines = List.copyOf(lines);
        deliveryTiers = deliveryTiers == null ? List.of() : List.copyOf(deliveryTiers);
        taxRules = taxRules == null ? List.of() : List.copyOf(taxRules);
        feeRules = feeRules == null ? List.of() : List.copyOf(feeRules);
        tip = tip == null ? Money.ZERO : tip;
    }
}
