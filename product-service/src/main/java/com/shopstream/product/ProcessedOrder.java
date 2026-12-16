package com.shopstream.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * NEW FILE - Step 2.8 idempotent stock reservation.
 * Every order id whose stock was already taken is stored here, so a duplicated
 * OrderPlaced can never reduce the stock twice.
 */
@Entity
@Table(name = "processed_orders")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedOrder {

    @Id
    @Column(name = "order_id", length = 64)
    private String orderId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;
}
