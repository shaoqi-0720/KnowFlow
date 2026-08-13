package com.knowflow.entity;


import lombok.Data;





@Data
public class EsDocument {

    private String id;             
    private String fileMd5;        
    private Integer chunkId;       
    private String textContent;    
    private Integer pageNumber;    
    private String anchorText;     
    private float[] vector;        
    private String modelVersion;   
    private String userId;         
    private String orgTag;         
    private boolean isPublic;      

    


    public EsDocument() {
    }

    


    public EsDocument(String id, String fileMd5, int chunkId, String content,
                     Integer pageNumber, String anchorText,
                     float[] vector, String modelVersion, 
                     String userId, String orgTag, boolean isPublic) {
        this.id = id;
        this.fileMd5 = fileMd5;
        this.chunkId = chunkId;
        this.textContent = content;
        this.pageNumber = pageNumber;
        this.anchorText = anchorText;
        this.vector = vector;
        this.modelVersion = modelVersion;
        this.userId = userId;
        this.orgTag = orgTag;
        this.isPublic = isPublic;
    }
    

}
