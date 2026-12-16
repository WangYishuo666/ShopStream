package com.shopstream.cart;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CartService {

    private final CartRepository cartRepository;
    private final OrderClient orderClient;

    /** Step 4.3 - the lifetime of a cart, also written in the README. */
    @Value("${app.cart.ttl-seconds:604800}")
    private long ttlSeconds;

    public Cart getCart(String userId) {
        return cartRepository.findById(userId).orElseGet(() -> emptyCart(userId));
    }

    public Cart addItem(String userId, Long productId, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be positive");
        }
        Cart cart = getCart(userId);

        Optional<CartItem> existing = cart.getItems().stream()
                .filter(item -> item.getProductId().equals(productId))
                .findFirst();

        if (existing.isPresent()) {
            existing.get().setQuantity(existing.get().getQuantity() + quantity);
        } else {
            cart.getItems().add(new CartItem(productId, quantity));
        }
        return save(cart);
    }

    public Cart updateQuantity(String userId, Long productId, Integer quantity) {
        if (quantity == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity is required");
        }
        Cart cart = getCart(userId);
        CartItem item = findItem(cart, productId);

        if (quantity <= 0) {
            cart.getItems().remove(item);
        } else {
            item.setQuantity(quantity);
        }
        return save(cart);
    }

    public Cart removeItem(String userId, Long productId) {
        Cart cart = getCart(userId);
        cart.getItems().removeIf(item -> item.getProductId().equals(productId));
        return save(cart);
    }

    public void clear(String userId) {
        cartRepository.deleteById(userId);
    }

    /**
     * Step 4.4 - the cart is cleared ONLY when order-service accepted the order.
     */
    public CheckoutResult checkout(String userId) {
        Cart cart = cartRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "cart is empty"));

        if (cart.getItems().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cart is empty");
        }

        CreateOrderRequest request = new CreateOrderRequest();
        request.setUserId(userId);
        request.setItems(cart.getItems().stream()
                .map(item -> new CreateOrderRequest.Item(item.getProductId(), item.getQuantity()))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new)));

        try {
            OrderResponse response = orderClient.create(request);
            boolean accepted = response != null
                    && ("PENDING".equals(response.getStatus()) || "CONFIRMED".equals(response.getStatus()));

            if (!accepted) {
                String status = response == null ? "no response" : response.getStatus();
                log.info("Checkout for user {} refused by order-service (status {})", userId, status);
                return CheckoutResult.rejected("order not accepted, cart kept (status " + status + ")");
            }

            cartRepository.deleteById(userId);
            log.info("Checkout for user {} created order {}", userId, response.getId());
            return CheckoutResult.accepted(response);

        } catch (FeignException e) {
            log.warn("Checkout for user {} failed: {}", userId, e.getMessage());
            return CheckoutResult.rejected("order-service error: " + e.status() + " " + e.contentUTF8());
        }
    }

    private Cart save(Cart cart) {
        cart.setTtl(ttlSeconds);
        return cartRepository.save(cart);
    }

    private CartItem findItem(Cart cart, Long productId) {
        List<CartItem> items = cart.getItems();
        for (CartItem item : items) {
            if (item.getProductId().equals(productId)) {
                return item;
            }
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "product " + productId + " is not in the cart");
    }

    private Cart emptyCart(String userId) {
        Cart cart = new Cart();
        cart.setUserId(userId);
        cart.setItems(new ArrayList<>());
        cart.setTtl(ttlSeconds);
        return cart;
    }
}
