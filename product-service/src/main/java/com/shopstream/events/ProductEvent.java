package com.shopstream.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Message of the topic product-events.
 * eventType: ProductCreated | ProductUpdated | ProductDeleted
 * The Kafka key is the product id.
 *
 * Copy this file to product-service AND search-service and keep the package
 * name identical: Spring's JsonDeserializer resolves the class from the
 * __TypeId__ header, so producer and consumer must share the same FQCN.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductEvent {

    private String eventType;
    private Long id;
    private String name;
    private String description;
    private String category;
    private BigDecimal price;
    private Integer stock;

    public static ProductEvent deleted(Long id) {
        return new ProductEvent("ProductDeleted", id, null, null, null, null, null);
    }
}
