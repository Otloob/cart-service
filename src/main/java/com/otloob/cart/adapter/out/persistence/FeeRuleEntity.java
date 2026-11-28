package com.otloob.cart.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Row of fee_rule (read-only). Unused columns are null. */
@Entity
@Table(name = "fee_rule")
public class FeeRuleEntity {
    @Id UUID id;
    @Column(name = "type") String type;
    @Column(name = "percent_bp") Integer percentBp;
    @Column(name = "threshold") Long threshold;
    @Column(name = "cap") Long cap;

    protected FeeRuleEntity() { }
}
