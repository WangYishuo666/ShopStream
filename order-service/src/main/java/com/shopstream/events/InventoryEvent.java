package com.shopstream.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Same FQCN as in product-service and notification-service.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryEvent {

    private String eventType;
    private String orderId;
    private String reason;
}
