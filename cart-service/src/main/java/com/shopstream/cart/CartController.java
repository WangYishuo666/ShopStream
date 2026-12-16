package com.shopstream.cart;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 4.3 - cart API. Through the gateway these become /api/carts/**.
 */
@RestController
@RequestMapping("/carts")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping("/{userId}")
    public Cart getCart(@PathVariable String userId) {
        return cartService.getCart(userId);
    }

    @PostMapping("/{userId}/items")
    public Cart addItem(@PathVariable String userId, @RequestBody AddItemRequest request) {
        return cartService.addItem(userId, request.getProductId(), request.getQuantity());
    }

    @PutMapping("/{userId}/items/{productId}")
    public Cart updateQuantity(@PathVariable String userId,
                               @PathVariable Long productId,
                               @RequestBody UpdateQuantityRequest request) {
        return cartService.updateQuantity(userId, productId, request.getQuantity());
    }

    @DeleteMapping("/{userId}/items/{productId}")
    public Cart removeItem(@PathVariable String userId, @PathVariable Long productId) {
        return cartService.removeItem(userId, productId);
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable String userId) {
        cartService.clear(userId);
    }

    @PostMapping("/{userId}/checkout")
    public CheckoutResult checkout(@PathVariable String userId) {
        return cartService.checkout(userId);
    }

    @Data
    public static class AddItemRequest {
        private Long productId;
        private Integer quantity;
    }

    @Data
    public static class UpdateQuantityRequest {
        private Integer quantity;
    }
}
