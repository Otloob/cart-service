package com.otloob.cart.adapter.out.persistence;

import com.otloob.cart.application.port.out.PricingRulesProvider;
import com.otloob.cart.domain.Money;
import com.otloob.cart.domain.pricing.DeliveryFeeTier;
import com.otloob.cart.domain.pricing.FeeRule;
import com.otloob.cart.domain.pricing.FeeType;
import com.otloob.cart.domain.pricing.TaxCategory;
import com.otloob.cart.domain.pricing.TaxRule;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Loads the rules from cart_db and converts table rows into domain records. */
@Component
class JpaPricingRulesProvider implements PricingRulesProvider {

    private final TaxRuleRepository taxRules;
    private final FeeRuleRepository feeRules;
    private final DeliveryFeeTierRepository tiers;

    JpaPricingRulesProvider(TaxRuleRepository taxRules, FeeRuleRepository feeRules, DeliveryFeeTierRepository tiers) {
        this.taxRules = taxRules;
        this.feeRules = feeRules;
        this.tiers = tiers;
    }

    @Override
    @Transactional(readOnly = true)
    public PricingRules current() {
        return new PricingRules(
                taxRules.findAll().stream()
                        .map(r -> new TaxRule(TaxCategory.valueOf(r.category), r.rateBp))
                        .toList(),
                feeRules.findAll().stream()
                        .map(r -> new FeeRule(FeeType.valueOf(r.type), r.percentBp, money(r.threshold), money(r.cap)))
                        .toList(),
                tiers.findAll().stream()
                        .map(r -> new DeliveryFeeTier(r.fromM, r.toM, Money.of(r.fee)))
                        .toList());
    }

    private static Money money(Long minor) {
        return minor == null ? null : Money.of(minor);
    }
}
