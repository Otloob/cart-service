package com.otloob.cart.domain;

import java.util.List;
import java.util.Objects;

/**
 * One line in the cart. snapshotPrice = unit price (item + options) when the line was last saved;
 * used to warn the user when the restaurant changes the price.
 */
public record CartLine(String lineId, String itemId, int quantity, List<String> optionIds, String notes, Money snapshotPrice) {

    public CartLine {
        optionIds = optionIds == null ? List.of() : List.copyOf(optionIds);
    }

    /** Same item, same options (any order), same notes -> we merge instead of adding a new line. */
    public boolean sameChoiceAs(String otherItemId, List<String> otherOptionIds, String otherNotes) {
        return itemId.equals(otherItemId)
                && optionIds.stream().sorted().toList().equals(otherOptionIds.stream().sorted().toList())
                && Objects.equals(notes, otherNotes);
    }

    public CartLine withQuantity(int newQuantity) {
        return new CartLine(lineId, itemId, newQuantity, optionIds, notes, snapshotPrice);
    }

    public CartLine withNotes(String newNotes) {
        return new CartLine(lineId, itemId, quantity, optionIds, newNotes, snapshotPrice);
    }

    public CartLine withSnapshotPrice(Money price) {
        return new CartLine(lineId, itemId, quantity, optionIds, notes, price);
    }
}
