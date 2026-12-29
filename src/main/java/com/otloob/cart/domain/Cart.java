package com.otloob.cart.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The shopping cart of one user. Immutable: every change returns a new Cart.
 * Rules: one restaurant per cart (MVP), quantity 1..50 per line.
 * version is used for optimistic concurrency (two devices editing the same cart).
 */
public record Cart(String userId, String restaurantId, List<CartLine> lines, String promoCode,
                   GeoPoint deliveryLocation, Money tip, long version) {

    public static final int MAX_QUANTITY = 50;

    public Cart {
        lines = lines == null ? List.of() : List.copyOf(lines);
        tip = tip == null ? Money.ZERO : tip;
    }

    public static Cart empty(String userId) {
        return new Cart(userId, null, List.of(), null, null, Money.ZERO, 0);
    }

    public boolean hasLines() {
        return !lines.isEmpty();
    }

    public Cart addItem(String newRestaurantId, String itemId, int quantity, List<String> optionIds,
                        String notes, Money unitPrice) {
        if (hasLines() && !restaurantId.equals(newRestaurantId)) {
            throw CartException.restaurantConflict();
        }
        List<String> options = optionIds == null ? List.of() : optionIds;
        List<CartLine> newLines = new ArrayList<>(lines);

        for (int i = 0; i < newLines.size(); i++) {
            CartLine line = newLines.get(i);
            if (line.sameChoiceAs(itemId, options, notes)) {
                int merged = checkQuantity(line.quantity() + quantity);
                newLines.set(i, line.withQuantity(merged).withSnapshotPrice(unitPrice));
                return copy(newRestaurantId, newLines, promoCode);
            }
        }
        newLines.add(new CartLine(newLineId(), itemId, checkQuantity(quantity), options, notes, unitPrice));
        return copy(newRestaurantId, newLines, promoCode);
    }

    /** quantity / notes are optional: null means "do not change". */
    public Cart updateLine(String lineId, Integer quantity, String notes) {
        List<CartLine> newLines = new ArrayList<>(lines);
        int index = indexOf(lineId);
        CartLine line = newLines.get(index);
        if (quantity != null) line = line.withQuantity(checkQuantity(quantity));
        if (notes != null) line = line.withNotes(notes);
        newLines.set(index, line);
        return copy(restaurantId, newLines, promoCode);
    }

    /** Removing the last line frees the cart for another restaurant and drops the promo. */
    public Cart removeLine(String lineId) {
        List<CartLine> newLines = new ArrayList<>(lines);
        newLines.remove(indexOf(lineId));
        return newLines.isEmpty() ? copy(null, newLines, null) : copy(restaurantId, newLines, promoCode);
    }

    public Cart withPromo(String code) {
        return copy(restaurantId, lines, code);
    }

    public Cart withoutPromo() {
        return copy(restaurantId, lines, null);
    }

    /**
     * The customer accepted the current prices: each line in livePrices (lineId -> price) gets it
     * as its new snapshot, so PRICE_CHANGED goes away. Lines not in the map are kept as they are.
     */
    public Cart withSnapshotPrices(Map<String, Money> livePrices) {
        List<CartLine> newLines = new ArrayList<>(lines.size());
        for (CartLine line : lines) {
            Money live = livePrices.get(line.lineId());
            newLines.add(live == null ? line : line.withSnapshotPrice(live));
        }
        return copy(restaurantId, newLines, promoCode);
    }

    public Cart withDelivery(GeoPoint location, Money newTip) {
        return new Cart(userId, restaurantId, lines, promoCode, location, newTip, version);
    }

    public Cart withVersion(long newVersion) {
        return new Cart(userId, restaurantId, lines, promoCode, deliveryLocation, tip, newVersion);
    }

    public List<String> itemIds() {
        return lines.stream().map(CartLine::itemId).distinct().toList();
    }

    public List<String> optionIds() {
        LinkedHashSet<String> all = new LinkedHashSet<>();
        lines.forEach(line -> all.addAll(line.optionIds()));
        return List.copyOf(all);
    }

    private Cart copy(String newRestaurantId, List<CartLine> newLines, String newPromo) {
        return new Cart(userId, newRestaurantId, newLines, newPromo, deliveryLocation, tip, version);
    }

    private int indexOf(String lineId) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).lineId().equals(lineId)) return i;
        }
        throw CartException.lineNotFound(lineId);
    }

    private static int checkQuantity(int quantity) {
        if (quantity < 1 || quantity > MAX_QUANTITY) throw CartException.quantityLimit(MAX_QUANTITY);
        return quantity;
    }

    private static String newLineId() {
        return "l_" + UUID.randomUUID().toString().substring(0, 8);
    }
}
