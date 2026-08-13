package com.knowflow.entity;

import lombok.Getter;
import lombok.Setter;


@Setter
@Getter
public class TextChunk {

    
    private int chunkId;       
    private String content;    
    private Integer pageNumber; 
    private String anchorText; 

    
    public TextChunk(int chunkId, String content) {
        this(chunkId, content, null, null);
    }

    public TextChunk(int chunkId, String content, Integer pageNumber, String anchorText) {
        this.chunkId = chunkId;
        this.content = content;
        this.pageNumber = pageNumber;
        this.anchorText = anchorText;
    }
}
