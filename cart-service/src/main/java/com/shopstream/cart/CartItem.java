package com.shopstream.cart;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One line of a shopping cart.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartItem {

    private Long productId;
    private Integer quantity;
}
