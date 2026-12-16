package com.shopstream.search;

import java.util.List;

/**
 * Small response wrapper so the client also sees the paging information.
 */
public record SearchResult(long total, int page, int size, List<ProductDocument> items) {
}
