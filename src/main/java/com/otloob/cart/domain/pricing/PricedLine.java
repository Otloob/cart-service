package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

/** One cart line with its current price. unitPrice = item price + selected options. */
public record PricedLine(String itemId, Money unitPrice, int quantity) {

    public PricedLine {
        if (unitPrice == null) throw new IllegalArgumentException("unitPrice is required");
        if (quantity < 1) throw new IllegalArgumentException("quantity must be at least 1");
    }

    public Money lineTotal() {
        return unitPrice.times(quantity);
    }
}
