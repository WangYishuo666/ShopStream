package com.shopstream.search;

import com.shopstream.events.ProductEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Step 3.3 - search-service keeps the products index in sync by consuming
 * product-events. The message key is the product id.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProductEventListener {

    private final ProductSearchRepository repository;

    @KafkaListener(topics = "${app.topics.product-events:product-events}", groupId = "search-service")
    public void onProductEvent(ProductEvent event) {
        if (event == null || event.getId() == null) {
            log.warn("Ignoring empty product event");
            return;
        }

        String type = event.getEventType() == null ? "" : event.getEventType();
        switch (type) {
            case "ProductCreated", "ProductUpdated" -> {
                repository.save(toDocument(event));
                log.info("Indexed product {} ({})", event.getId(), type);
            }
            case "ProductDeleted" -> {
                repository.deleteById(String.valueOf(event.getId()));
                log.info("Removed product {} from the index", event.getId());
            }
            default -> log.warn("Unknown product event type '{}' for product {}", type, event.getId());
        }
    }

    private ProductDocument toDocument(ProductEvent event) {
        return new ProductDocument(
                String.valueOf(event.getId()),
                event.getName(),
                event.getDescription(),
                event.getCategory(),
                event.getPrice() == null ? null : event.getPrice().doubleValue(),
                event.getStock());
    }
}
