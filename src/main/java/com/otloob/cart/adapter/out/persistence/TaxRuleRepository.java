package com.otloob.cart.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TaxRuleRepository extends JpaRepository<TaxRuleEntity, UUID> {
}
