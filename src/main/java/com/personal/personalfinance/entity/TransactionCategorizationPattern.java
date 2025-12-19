package com.personal.personalfinance.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDateTime;

@Entity
@Table(name = "transaction_categorization_patterns", 
       indexes = {
           @Index(name = "idx_user_keyword", columnList = "user_id, keyword"),
           @Index(name = "idx_category", columnList = "category_id")
       },
       uniqueConstraints = {
           @UniqueConstraint(name = "unique_user_keyword", columnNames = {"user_id", "keyword"})
       })
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionCategorizationPattern {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "keyword", nullable = false, length = 100)
    private String keyword;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private SpendCategory category;
    
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    
    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    // Constructor for easy creation
    public TransactionCategorizationPattern(String keyword, User user, SpendCategory category) {
        this.keyword = keyword;
        this.user = user;
        this.category = category;
    }
    
    // Convenience getters for common usage
    public Long getUserId() {
        return user != null ? user.getId() : null;
    }
    
    public Long getCategoryId() {
        return category != null ? category.getId() : null;
    }
    
    public String getCategoryName() {
        return category != null ? category.getName() : null;
    }
}