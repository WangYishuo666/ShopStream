package com.shopstream.order_comsumer;

import org.springframework.data.elasticsearch.annotations.Document;

@Document(indexName = "order")
public class Order {
    private String id;
    private String content;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}