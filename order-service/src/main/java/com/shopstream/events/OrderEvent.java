package com.shopstream.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Same FQCN as in product-service and notification-service - required so that
 * the __TypeId__ header written by the producer can be resolved here.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderEvent {

    private String eventType;
    private String orderId;
    private List<Item> items;
    private BigDecimal totalPrice;
    private String reason;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private Long productId;
        private Integer quantity;
    }

    public static OrderEvent placed(String orderId, List<Item> items, BigDecimal totalPrice) {
        return new OrderEvent("OrderPlaced", orderId, items, totalPrice, null);
    }

    public static OrderEvent confirmed(String orderId, BigDecimal totalPrice) {
        return new OrderEvent("OrderConfirmed", orderId, null, totalPrice, null);
    }

    public static OrderEvent rejected(String orderId, BigDecimal totalPrice, String reason) {
        return new OrderEvent("OrderRejected", orderId, null, totalPrice, reason);
    }
}
