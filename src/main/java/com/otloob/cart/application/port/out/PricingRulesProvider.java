package com.otloob.cart.application.port.out;

import com.otloob.cart.domain.pricing.DeliveryFeeTier;
import com.otloob.cart.domain.pricing.FeeRule;
import com.otloob.cart.domain.pricing.TaxRule;

import java.util.List;

/** Reads the pricing rules (tax_rule, fee_rule, delivery_fee_tier in cart_db). */
public interface PricingRulesProvider {

    PricingRules current();

    record PricingRules(List<TaxRule> taxRules, List<FeeRule> feeRules, List<DeliveryFeeTier> deliveryTiers) {
    }
}
