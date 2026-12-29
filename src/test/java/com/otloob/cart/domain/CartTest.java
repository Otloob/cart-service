package com.otloob.cart.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CartTest {

    private static final Money BURGER = Money.of(24500);

    @Test
    void addingTheSameChoiceTwiceMergesIntoOneLine() {
        Cart cart = Cart.empty("u1")
                .addItem("rst_1", "itm_burger", 1, List.of("op_double"), null, BURGER)
                .addItem("rst_1", "itm_burger", 2, List.of("op_double"), null, BURGER);

        assertThat(cart.lines()).hasSize(1);
        assertThat(cart.lines().getFirst().quantity()).isEqualTo(3);
    }

    @Test
    void differentOptionsMakeANewLine() {
        Cart cart = Cart.empty("u1")
                .addItem("rst_1", "itm_burger", 1, List.of("op_double"), null, BURGER)
                .addItem("rst_1", "itm_burger", 1, List.of(), null, Money.of(18500));

        assertThat(cart.lines()).hasSize(2);
    }

    @Test
    void rejectsItemsFromASecondRestaurant() {
        Cart cart = Cart.empty("u1").addItem("rst_1", "itm_burger", 1, List.of(), null, BURGER);

        assertThatThrownBy(() -> cart.addItem("rst_2", "itm_pizza", 1, List.of(), null, Money.of(9000)))
                .isInstanceOf(CartException.class)
                .extracting("code").isEqualTo("CART_RESTAURANT_CONFLICT");
    }

    @Test
    void removingTheLastLineFreesTheCartForAnotherRestaurant() {
        Cart cart = Cart.empty("u1").addItem("rst_1", "itm_burger", 1, List.of(), null, BURGER).withPromo("OTLOOB20");
        String lineId = cart.lines().getFirst().lineId();

        Cart emptied = cart.removeLine(lineId);

        assertThat(emptied.hasLines()).isFalse();
        assertThat(emptied.restaurantId()).isNull();
        assertThat(emptied.promoCode()).isNull();
        emptied.addItem("rst_2", "itm_pizza", 1, List.of(), null, Money.of(9000)); // no conflict now
    }

    @Test
    void quantityMustStayBetween1And50() {
        Cart cart = Cart.empty("u1").addItem("rst_1", "itm_burger", 49, List.of(), null, BURGER);

        assertThatThrownBy(() -> cart.addItem("rst_1", "itm_burger", 2, List.of(), null, BURGER))
                .extracting("code").isEqualTo("QUANTITY_LIMIT_EXCEEDED");
        assertThatThrownBy(() -> cart.updateLine(cart.lines().getFirst().lineId(), 0, null))
                .extracting("code").isEqualTo("QUANTITY_LIMIT_EXCEEDED");
    }

    @Test
    void unknownLineIsNotFound() {
        assertThatThrownBy(() -> Cart.empty("u1").removeLine("l_missing"))
                .extracting("code").isEqualTo("CART_LINE_NOT_FOUND");
    }

    @Test
    void acceptingPricesUpdatesOnlyTheLinesGiven() {
        Cart cart = Cart.empty("u1")
                .addItem("rst_1", "itm_burger", 1, List.of(), null, Money.of(18500))
                .addItem("rst_1", "itm_fries", 1, List.of(), null, Money.of(4000));
        String burgerLine = cart.lines().get(0).lineId();

        Cart accepted = cart.withSnapshotPrices(Map.of(burgerLine, Money.of(21000)));

        assertThat(accepted.lines().get(0).snapshotPrice()).isEqualTo(Money.of(21000)); // new price
        assertThat(accepted.lines().get(1).snapshotPrice()).isEqualTo(Money.of(4000));  // not in the map: kept
        assertThat(cart.lines().get(0).snapshotPrice()).isEqualTo(Money.of(18500));     // old cart unchanged (immutable)
    }

    @Test
    void distanceBetweenTwoPointsInCairo() {
        GeoPoint restaurant = new GeoPoint(30.0444, 31.2357);
        GeoPoint customer = new GeoPoint(30.0600, 31.2357);

        assertThat(restaurant.distanceMetersTo(customer)).isBetween(1700, 1770); // ~1.7 km
    }
}
