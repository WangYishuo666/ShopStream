package com.shopstream.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Same fully qualified name as in product-service.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryEvent {

    private String eventType;
    private String orderId;
    private String reason;
}
