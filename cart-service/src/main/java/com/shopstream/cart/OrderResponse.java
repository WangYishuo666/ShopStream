package com.shopstream.cart;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * What order-service answers to POST /orders.
 */
@Data
public class OrderResponse {

    private String id;
    private BigDecimal totalPrice;
    private String status;

    private List<Item> items;

    @Data
    public static class Item {
        private Long productId;
        private Integer quantity;
        private BigDecimal productPrice;
    }
}
