package com.shopstream.search;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.Criteria;
import org.springframework.data.elasticsearch.core.query.CriteriaQuery;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SearchService {

    private final ProductSearchRepository repository;
    private final ElasticsearchOperations elasticsearchOperations;

    /**
     * Step 3.5 - text query on name and description, optional category filter,
     * optional price range and paging.
     */
    public SearchResult search(String q, String category, Double minPrice, Double maxPrice, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), size <= 0 ? 10 : Math.min(size, 100));

        boolean textOnly = StringUtils.hasText(q)
                && !StringUtils.hasText(category)
                && minPrice == null
                && maxPrice == null;

        // Simple case -> derived repository method with a match query.
        if (textOnly) {
            Page<ProductDocument> result = repository.searchByText(q, pageable);
            return new SearchResult(result.getTotalElements(), pageable.getPageNumber(),
                    pageable.getPageSize(), result.getContent());
        }

        // Combined case -> ElasticsearchOperations with a Criteria query.
        Criteria criteria = new Criteria();
        if (StringUtils.hasText(q)) {
            criteria = criteria.and(new Criteria("name").matches(q)
                    .or(new Criteria("description").matches(q)));
        }
        if (StringUtils.hasText(category)) {
            criteria = criteria.and(new Criteria("category").is(category));
        }
        if (minPrice != null) {
            criteria = criteria.and(new Criteria("price").greaterThanEqual(minPrice));
        }
        if (maxPrice != null) {
            criteria = criteria.and(new Criteria("price").lessThanEqual(maxPrice));
        }

        Query query = new CriteriaQuery(criteria, pageable);
        SearchHits<ProductDocument> hits = elasticsearchOperations.search(query, ProductDocument.class);

        List<ProductDocument> items = hits.getSearchHits().stream()
                .map(SearchHit::getContent)
                .toList();

        return new SearchResult(hits.getTotalHits(), pageable.getPageNumber(), pageable.getPageSize(), items);
    }
}
