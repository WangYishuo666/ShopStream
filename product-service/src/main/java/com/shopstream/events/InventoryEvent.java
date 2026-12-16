package com.shopstream.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Message of the topic inventory-events.
 * eventType: StockReserved | StockRejected
 * The Kafka key is the order id.
 * Copy to product-service, order-service and notification-service.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryEvent {

    private String eventType;
    private String orderId;
    private String reason;

    public static InventoryEvent reserved(String orderId) {
        return new InventoryEvent("StockReserved", orderId, null);
    }

    public static InventoryEvent rejected(String orderId, String reason) {
        return new InventoryEvent("StockRejected", orderId, reason);
    }
}
