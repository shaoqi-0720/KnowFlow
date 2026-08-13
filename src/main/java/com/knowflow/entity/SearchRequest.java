package com.knowflow.entity;

import lombok.Data;

@Data
public class SearchRequest {
    private String query; 
    private int topK;     
}
