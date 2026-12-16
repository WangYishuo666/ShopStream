package com.shopstream.search;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Extra safety for a cold start: a brand new Elasticsearch node has an empty
 * products index, while MySQL may already hold rows. product-events only cover
 * changes made after the stack is up, so on boot we pull the current catalogue
 * from product-service (through Eureka) and rebuild the index once.
 *
 * The task runs on a background thread and gives up quietly after a few
 * attempts, so a temporary unavailability never blocks startup.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class IndexBootstrap implements ApplicationRunner {

    private static final String CATALOGUE_URL = "http://product-service/products";
    private static final int MAX_ATTEMPTS = 12;
    private static final long DELAY_MS = 10_000L;

    private final RestTemplate loadBalancedRestTemplate;
    private final ProductSearchRepository repository;

    @Override
    public void run(ApplicationArguments args) {
        Thread worker = new Thread(this::bootstrap, "index-bootstrap");
        worker.setDaemon(true);
        worker.start();
    }

    private void bootstrap() {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                ProductSnapshot[] products = loadBalancedRestTemplate
                        .getForObject(CATALOGUE_URL, ProductSnapshot[].class);

                if (products == null) {
                    return;
                }

                Set<String> liveIds = new HashSet<>();
                for (ProductSnapshot product : products) {
                    liveIds.add(String.valueOf(product.id()));
                    repository.save(new ProductDocument(
                            String.valueOf(product.id()),
                            product.name(),
                            product.description(),
                            product.category(),
                            product.price() == null ? null : product.price().doubleValue(),
                            product.stock()));
                }

                // drop documents whose product no longer exists in the catalogue
                for (ProductDocument indexed : repository.findAll()) {
                    if (!liveIds.contains(indexed.getId())) {
                        repository.deleteById(indexed.getId());
                        log.info("Bootstrap removed stale document {}", indexed.getId());
                    }
                }

                log.info("Search index bootstrapped with {} products on attempt {}", products.length, attempt);
                return;
            } catch (Exception ex) {
                log.warn("Search index bootstrap attempt {}/{} failed: {}", attempt, MAX_ATTEMPTS, ex.getMessage());
                try {
                    Thread.sleep(DELAY_MS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        log.warn("Search index bootstrap gave up; the index will be filled by product-events");
    }

    record ProductSnapshot(Long id, String name, String description, String category,
                           BigDecimal price, Integer stock) {
    }
}
