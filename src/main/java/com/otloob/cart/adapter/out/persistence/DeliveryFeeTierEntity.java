package com.otloob.cart.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Row of delivery_fee_tier (read-only). */
@Entity
@Table(name = "delivery_fee_tier")
public class DeliveryFeeTierEntity {
    @Id UUID id;
    @Column(name = "from_m") int fromM;
    @Column(name = "to_m") int toM;
    @Column(name = "fee") long fee;

    protected DeliveryFeeTierEntity() { }
}
