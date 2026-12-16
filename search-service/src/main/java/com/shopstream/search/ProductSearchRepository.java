package com.shopstream.search;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.annotations.Query;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

public interface ProductSearchRepository extends ElasticsearchRepository<ProductDocument, String> {

    /**
     * Step 3.5 - the simple case: only a text query, no filters.
     * A match query on name OR description.
     */
    @Query("{\"bool\":{\"should\":[{\"match\":{\"name\":\"?0\"}},{\"match\":{\"description\":\"?0\"}}],"
            + "\"minimum_should_match\":1}}")
    Page<ProductDocument> searchByText(String text, Pageable pageable);
}
