package com.otloob.cart.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Row of tax_rule (read-only). */
@Entity
@Table(name = "tax_rule")
public class TaxRuleEntity {
    @Id UUID id;
    @Column(name = "category") String category;
    @Column(name = "rate_bp") int rateBp;

    protected TaxRuleEntity() { }
}
