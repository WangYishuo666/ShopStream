package com.shopstream.product;

import com.shopstream.events.ProductEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * REPLACES product-service/.../product/ProductService.java
 *
 * What changed compared to the old file:
 *  1. CRUD still works exactly the same (same method names, same behaviour).
 *  2. Every change publishes ProductCreated / ProductUpdated / ProductDeleted
 *     on product-events with the product id as message key  (Step 2.3 / 3.2).
 *  3. GET by id is cached in Redis and the entry is evicted on write (Step 4.5).
 *  4. The stock listener moved out of this class into OrderEventListener.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository productRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.topics.product-events:product-events}")
    private String productEventsTopic;

    @Transactional
    public Product createProduct(Product product) {
        Product saved = productRepository.save(product);
        publish("ProductCreated", saved);
        return saved;
    }

    @Cacheable(cacheNames = "products", key = "#id")
    @Transactional(readOnly = true)
    public Product getById(Long id) {
        log.info("Loading product {} from the database (cache miss)", id);
        return productRepository.findById(id).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<Product> listAll() {
        return productRepository.findAll();
    }

    @Transactional
    @CacheEvict(cacheNames = "products", key = "#id")
    public Product updateProduct(Long id, Product update) {
        Product old = productRepository.findById(id).orElseThrow();
        old.setName(update.getName());
        old.setDescription(update.getDescription());
        old.setCategory(update.getCategory());
        old.setPrice(update.getPrice());
        old.setStock(update.getStock());
        Product saved = productRepository.save(old);
        publish("ProductUpdated", saved);
        return saved;
    }

    @Transactional
    @CacheEvict(cacheNames = "products", key = "#id")
    public void deleteProduct(Long id) {
        productRepository.findById(id).orElseThrow();
        productRepository.deleteById(id);
        kafkaTemplate.send(productEventsTopic, String.valueOf(id), ProductEvent.deleted(id));
    }

    private void publish(String type, Product p) {
        ProductEvent event = new ProductEvent(type, p.getId(), p.getName(), p.getDescription(),
                p.getCategory(), p.getPrice(), p.getStock());
        kafkaTemplate.send(productEventsTopic, String.valueOf(p.getId()), event);
    }
}
