package com.otloob.cart.adapter.in.web;

import com.otloob.cart.application.CartView;
import com.otloob.cart.domain.Money;
import com.otloob.cart.domain.pricing.PriceBreakdown;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

/** JSON shapes of the public cart API. Money is always long minor units (piasters). */
final class CartDtos {

    private CartDtos() {
    }

    // ---------------- requests ----------------

    record AddItemRequest(
            @NotBlank String restaurantId,
            @NotBlank String itemId,
            @Min(1) @Max(50) int quantity,
            List<@NotBlank String> optionIds,
            @Size(max = 200) String notes) { }

    /** Both fields optional: send only what changes. */
    record UpdateLineRequest(
            @Min(1) @Max(50) Integer quantity,
            @Size(max = 200) String notes) { }

    record ApplyPromoRequest(@NotBlank @Size(max = 32) String code) { }

    record DeliveryRequest(
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
            @PositiveOrZero Long tip) { }

    /** Internal: order-service tells which cart version it ordered, and for which order. */
    record ConsumeRequest(
            @NotNull @Positive Long expectedVersion,
            @NotBlank String orderId) { }

    // ---------------- response ----------------

    record CartResponse(String restaurantId, String currency, long version, List<LineResponse> lines,
                        PromoResponse promo, PricingResponse pricing, List<WarningResponse> warnings) {

        static CartResponse from(CartView view) {
            return new CartResponse(
                    view.cart().restaurantId(),
                    "EGP",
                    view.cart().version(),
                    view.lines().stream().map(LineResponse::from).toList(),
                    view.promo() == null ? null : new PromoResponse(view.promo().code(), view.promo().discount().minor()),
                    PricingResponse.from(view.pricing()),
                    view.warnings().stream().map(w -> new WarningResponse(w.code(), w.lineId(), w.detail())).toList());
        }
    }

    record LineResponse(String lineId, String itemId, String name, List<String> optionIds, Long unitPrice,
                        int quantity, Long lineTotal, String notes, boolean available) {

        static LineResponse from(CartView.LineView l) {
            return new LineResponse(l.line().lineId(), l.line().itemId(), l.name(), l.line().optionIds(),
                    minor(l.unitPrice()), l.line().quantity(), minor(l.lineTotal()), l.line().notes(), l.available());
        }
    }

    record PromoResponse(String code, long discount) { }

    record PricingResponse(long subtotal, long promoDiscount, long deliveryFee, long serviceFee,
                           long smallOrderFee, long tax, long tip, long total) {

        static PricingResponse from(PriceBreakdown b) {
            return new PricingResponse(b.subtotal().minor(), b.promoDiscount().minor(), b.deliveryFee().minor(),
                    b.serviceFee().minor(), b.smallOrderFee().minor(), b.tax().minor(), b.tip().minor(), b.total().minor());
        }
    }

    record WarningResponse(String code, String lineId, String detail) { }

    private static Long minor(Money money) {
        return money == null ? null : money.minor();
    }
}
