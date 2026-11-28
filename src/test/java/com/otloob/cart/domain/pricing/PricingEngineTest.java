package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PricingEngineTest {

    private final PricingEngine engine = new PricingEngine();

    // Egypt rules from the v1 worked example: VAT 14% on food, delivery and service.
    private static final List<TaxRule> EGYPT_VAT = List.of(
            new TaxRule(TaxCategory.FOOD, 1400),
            new TaxRule(TaxCategory.DELIVERY, 1400),
            new TaxRule(TaxCategory.SERVICE, 1400));

    private static final List<FeeRule> FEES = List.of(
            FeeRule.service(100, Money.of(1000)),               // 1%, max 10 EGP
            FeeRule.smallOrder(Money.of(5000), Money.of(1500))); // below 50 EGP pay the gap, max 15 EGP

    private static final List<DeliveryFeeTier> TIERS = List.of(
            new DeliveryFeeTier(0, 3000, Money.of(1500)),     // 0-3 km  -> 15 EGP
            new DeliveryFeeTier(3000, 6000, Money.of(2500))); // 3-6 km  -> 25 EGP

    // 2 x Burger (185) + Double (60) = 2 x 245 EGP
    private static final List<PricedLine> TWO_BURGERS =
            List.of(new PricedLine("burger", Money.of(18500 + 6000), 2));

    private static final Promo OTLOOB20 = Promo.percent("OTLOOB20", 2000, Money.of(10000)); // 20%, max 100 EGP

    private PricingInput input(List<PricedLine> lines, Promo promo, DeliveryContext delivery) {
        return new PricingInput(lines, promo, delivery, TIERS, EGYPT_VAT, FEES, Money.ZERO);
    }

    @Test
    void reproducesTheWorkedExampleFromTheDesignDoc() {
        PriceBreakdown bill = engine.price(input(TWO_BURGERS, OTLOOB20, DeliveryContext.byDistance(2000)));

        assertThat(bill.subtotal()).isEqualTo(Money.of(49000));      // 490.00
        assertThat(bill.promoDiscount()).isEqualTo(Money.of(9800));  // -98.00
        assertThat(bill.deliveryFee()).isEqualTo(Money.of(1500));    // 15.00
        assertThat(bill.serviceFee()).isEqualTo(Money.of(490));      // 4.90
        assertThat(bill.smallOrderFee()).isEqualTo(Money.ZERO);
        assertThat(bill.tax()).isEqualTo(Money.of(5767));            // 57.67
        assertThat(bill.total()).isEqualTo(Money.of(46957));         // 469.57
    }

    @Test
    void worksWithoutAnyPromotion() {
        PriceBreakdown bill = engine.price(input(TWO_BURGERS, null, DeliveryContext.byDistance(2000)));

        assertThat(bill.promoDiscount()).isEqualTo(Money.ZERO);
        assertThat(bill.tax()).isEqualTo(Money.of(7139));    // 68.60 + 2.10 + 0.69
        assertThat(bill.total()).isEqualTo(Money.of(58129)); // 490 + 15 + 4.90 + 71.39
    }

    @Test
    void addsTipToTheTotal() {
        PricingInput withTip = new PricingInput(TWO_BURGERS, OTLOOB20, DeliveryContext.byDistance(2000),
                TIERS, EGYPT_VAT, FEES, Money.of(1000));

        assertThat(engine.price(withTip).total()).isEqualTo(Money.of(46957 + 1000));
    }

    @Test
    void percentPromoIsCappedByItsMaximum() {
        Promo smallCap = Promo.percent("CAP50", 2000, Money.of(5000)); // 20%, max 50 EGP

        PriceBreakdown bill = engine.price(input(TWO_BURGERS, smallCap, DeliveryContext.byDistance(2000)));

        assertThat(bill.promoDiscount()).isEqualTo(Money.of(5000));
    }

    @Test
    void fixedPromoNeverGoesBelowZero() {
        Promo huge = Promo.fixed("HUGE", Money.of(100000)); // 1000 EGP off a 490 EGP order

        PriceBreakdown bill = engine.price(input(TWO_BURGERS, huge, DeliveryContext.byDistance(2000)));

        assertThat(bill.promoDiscount()).isEqualTo(Money.of(49000));
        assertThat(bill.total()).isEqualTo(Money.of(1500 + 490 + 210 + 69)); // delivery + service + their tax
    }

    @Test
    void freeDeliveryPromoRemovesTheDeliveryFee() {
        PriceBreakdown bill = engine.price(input(TWO_BURGERS, Promo.freeDelivery("FREEDEL"), DeliveryContext.byDistance(2000)));

        assertThat(bill.deliveryFee()).isEqualTo(Money.ZERO);
        assertThat(bill.promoDiscount()).isEqualTo(Money.ZERO);
    }

    @Test
    void restaurantDeliveryFeeWinsOverTiers() {
        // 9 km is outside every tier, but the restaurant sets its own fee
        PriceBreakdown bill = engine.price(input(TWO_BURGERS, null, DeliveryContext.restaurantFee(9000, Money.of(2000))));

        assertThat(bill.deliveryFee()).isEqualTo(Money.of(2000));
    }

    @Test
    void picksTheTierForTheDistance() {
        PriceBreakdown bill = engine.price(input(TWO_BURGERS, null, DeliveryContext.byDistance(4500)));

        assertThat(bill.deliveryFee()).isEqualTo(Money.of(2500));
    }

    @Test
    void serviceFeeIsCapped() {
        List<PricedLine> bigOrder = List.of(new PricedLine("family-meal", Money.of(200000), 1)); // 2000 EGP

        PriceBreakdown bill = engine.price(input(bigOrder, null, DeliveryContext.byDistance(2000)));

        assertThat(bill.serviceFee()).isEqualTo(Money.of(1000)); // 1% = 20 EGP, capped at 10
    }

    @Test
    void smallOrderPaysTheGapUpToTheCap() {
        List<PricedLine> fortyPounds = List.of(new PricedLine("fries", Money.of(4000), 1));
        List<PricedLine> tenPounds = List.of(new PricedLine("water", Money.of(1000), 1));

        PriceBreakdown forty = engine.price(input(fortyPounds, null, DeliveryContext.byDistance(2000)));
        PriceBreakdown ten = engine.price(input(tenPounds, null, DeliveryContext.byDistance(2000)));

        assertThat(forty.smallOrderFee()).isEqualTo(Money.of(1000)); // 50 - 40 = 10 EGP
        assertThat(forty.total()).isEqualTo(Money.of(7456));         // 40 + 15 + 10 + 0.40 + tax 9.16
        assertThat(ten.smallOrderFee()).isEqualTo(Money.of(1500));   // gap 40 EGP, capped at 15
    }

    // ---- failure cases ----

    @Test
    void failsWhenNoTierCoversTheDistance() {
        assertThatThrownBy(() -> engine.price(input(TWO_BURGERS, null, DeliveryContext.byDistance(10000))))
                .isInstanceOf(DeliveryNotAvailableException.class);
    }

    @Test
    void rejectsAnEmptyCart() {
        assertThatThrownBy(() -> input(List.of(), null, DeliveryContext.byDistance(2000)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsZeroQuantity() {
        assertThatThrownBy(() -> new PricedLine("burger", Money.of(18500), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
