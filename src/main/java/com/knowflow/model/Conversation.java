package com.knowflow.model;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "conversations", indexes = {
        @Index(name = "idx_user_id", columnList = "user_id"),
        @Index(name = "idx_timestamp", columnList = "timestamp"),
        @Index(name = "idx_conversation_id", columnList = "conversation_id")
})
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id; 

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user; 

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question; 

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer; 

    @Column(name = "conversation_id", length = 64)
    private String conversationId; 

    @Column(name = "reference_mappings_json", columnDefinition = "LONGTEXT")
    private String referenceMappingsJson; 

    @CreationTimestamp
    private LocalDateTime timestamp; 
}
