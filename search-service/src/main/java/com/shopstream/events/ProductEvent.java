package com.shopstream.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Same fully qualified name as in product-service, so the __TypeId__ header
 * written by the producer can be resolved on the consumer side.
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
}
