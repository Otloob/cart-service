package com.otloob.cart.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void addsSubtractsAndMultiplies() {
        Money burgerWithDouble = Money.of(18500).plus(Money.of(6000)); // 185 + 60 = 245 EGP

        assertThat(burgerWithDouble.times(2)).isEqualTo(Money.of(49000));            // 490 EGP
        assertThat(Money.of(49000).minus(Money.of(9800))).isEqualTo(Money.of(39200)); // 490 - 98
    }

    @Test
    void percentUsesBasisPoints() {
        assertThat(Money.of(49000).percent(2000)).isEqualTo(Money.of(9800)); // 20% of 490 = 98
        assertThat(Money.of(49000).percent(100)).isEqualTo(Money.of(490));   // 1% of 490 = 4.90
    }

    @Test
    void percentRoundsHalfEven() {
        // VAT from the worked example: 14% of 411.90 = 57.666 -> 57.67
        assertThat(Money.of(41190).percent(1400)).isEqualTo(Money.of(5767));

        // Exactly half: round to the nearest EVEN number (banker's rounding)
        assertThat(Money.of(5).percent(1000)).isEqualTo(Money.of(0));  // 0.5 -> 0
        assertThat(Money.of(15).percent(1000)).isEqualTo(Money.of(2)); // 1.5 -> 2
        assertThat(Money.of(25).percent(1000)).isEqualTo(Money.of(2)); // 2.5 -> 2
    }

    @Test
    void minPicksTheSmallerAmount() {
        Money cap = Money.of(1000); // service fee cap 10 EGP

        assertThat(Money.of(490).min(cap)).isEqualTo(Money.of(490));
        assertThat(Money.of(1500).min(cap)).isEqualTo(cap);
    }

    @Test
    void rejectsNegativeMoney() {
        assertThatThrownBy(() -> Money.of(-1))
                .isInstanceOf(IllegalArgumentException.class);

        // discount bigger than the amount must fail, not produce a negative total
        assertThatThrownBy(() -> Money.of(100).minus(Money.of(200)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
