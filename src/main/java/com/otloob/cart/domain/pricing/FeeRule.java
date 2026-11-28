package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

/**
 * One row of fee_rule. Unused fields are null.
 *   SERVICE:     uses percentBp and cap
 *   SMALL_ORDER: uses threshold and cap
 */
public record FeeRule(FeeType type, Integer percentBp, Money threshold, Money cap) {

    public FeeRule {
        if (type == null) throw new IllegalArgumentException("type is required");
    }

    public static FeeRule service(int percentBp, Money cap) {
        return new FeeRule(FeeType.SERVICE, percentBp, null, cap);
    }

    public static FeeRule smallOrder(Money threshold, Money cap) {
        return new FeeRule(FeeType.SMALL_ORDER, null, threshold, cap);
    }
}
