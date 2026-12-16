package com.shopstream.cart;

import java.math.BigDecimal;

/**
 * Result of "turn my cart into an order".
 */
public record CheckoutResult(boolean accepted, String orderId, String status, BigDecimal totalPrice, String message) {

    public static CheckoutResult accepted(OrderResponse response) {
        return new CheckoutResult(true, response.getId(), response.getStatus(),
                response.getTotalPrice(), "order created, cart cleared");
    }

    public static CheckoutResult rejected(String message) {
        return new CheckoutResult(false, null, null, null, message);
    }
}
