package com.shopstream.product;

import com.shopstream.events.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * NEW FILE - Step 2.5 + 2.8.
 * Reserves stock for a whole order inside ONE database transaction and makes
 * the operation idempotent.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StockReservationService {

    private final ProductRepository productRepository;
    private final ProcessedOrderRepository processedOrderRepository;
    private final CacheManager cacheManager;

    @Transactional
    public ReservationResult reserve(String orderId, List<OrderEvent.Item> items) {

        // (1) idempotency: an OrderPlaced may be delivered more than once
        if (processedOrderRepository.existsById(orderId)) {
            log.info("Order {} was already processed, stock stays untouched", orderId);
            return ReservationResult.duplicate(orderId);
        }
        if (items == null || items.isEmpty()) {
            return ReservationResult.rejected(orderId, "order has no items");
        }

        // (2) validate the whole order first, so a rejection never leaves a half state
        List<Product> products = new ArrayList<>();
        for (OrderEvent.Item item : items) {
            Product product = productRepository.findById(item.getProductId()).orElse(null);
            if (product == null) {
                return ReservationResult.rejected(orderId, "product " + item.getProductId() + " not found");
            }
            if (item.getQuantity() == null || item.getQuantity() <= 0) {
                return ReservationResult.rejected(orderId, "invalid quantity for product " + item.getProductId());
            }
            if (product.getStock() < item.getQuantity()) {
                return ReservationResult.rejected(orderId, "not enough stock for product " + product.getId()
                        + " (available " + product.getStock() + ", requested " + item.getQuantity() + ")");
            }
            products.add(product);
        }

        // (3) apply the reservation
        for (int i = 0; i < items.size(); i++) {
            Product product = products.get(i);
            product.setStock(product.getStock() - items.get(i).getQuantity());
            productRepository.save(product);

            Cache cache = cacheManager.getCache("products");
            if (cache != null) {
                cache.evict(product.getId());
            }
        }

        // (4) remember the order id
        processedOrderRepository.save(new ProcessedOrder(orderId, Instant.now()));
        log.info("Stock reserved for order {} ({} line(s))", orderId, items.size());
        return ReservationResult.reserved(orderId);
    }
}
