package com.otloob.cart.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount of money in minor units (piasters). 15.00 EGP = Money.of(1500).
 * MVP is EGP only, so there is no currency field yet.
 * Immutable: every operation returns a new Money.
 */
public record Money(long minor) {

    public static final Money ZERO = new Money(0);

    private static final int BASIS_POINTS_IN_100_PERCENT = 10_000;

    public Money {
        if (minor < 0) {
            throw new IllegalArgumentException("Money cannot be negative: " + minor);
        }
    }

    public static Money of(long minor) {
        return new Money(minor);
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(minor, other.minor));
    }

    /** Throws if the result would be negative (e.g. a discount bigger than the subtotal). */
    public Money minus(Money other) {
        return new Money(Math.subtractExact(minor, other.minor));
    }

    public Money times(int quantity) {
        return new Money(Math.multiplyExact(minor, quantity));
    }

    /**
     * A percentage of this amount, rate in basis points (1% = 100 bp), rounded HALF_EVEN.
     * Example: Money.of(41190).percent(1400) = Money.of(5767)  (14% of 411.90 = 57.666 -> 57.67)
     */
    public Money percent(int basisPoints) {
        BigDecimal result = BigDecimal.valueOf(minor)
                .multiply(BigDecimal.valueOf(basisPoints))
                .divide(BigDecimal.valueOf(BASIS_POINTS_IN_100_PERCENT), 0, RoundingMode.HALF_EVEN);
        return new Money(result.longValueExact());
    }

    public Money min(Money other) {
        return minor <= other.minor ? this : other;
    }

    public boolean isLessThan(Money other) {
        return minor < other.minor;
    }
}
