package com.personal.personalfinance.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.hibernate.annotations.Where;

@Entity
@Table(name = "transactions",
       indexes = {
           @Index(name = "idx_transaction_datetime", columnList = "transaction_datetime"),
           @Index(name = "idx_transaction_hash", columnList = "transaction_hash"),
           @Index(name = "idx_auto_categorized", columnList = "auto_categorized"),
           @Index(name = "idx_transaction_user_id", columnList = "user_id"),
           @Index(name = "idx_transaction_user_datetime", columnList = "user_id, transaction_datetime"),
           @Index(name = "idx_transaction_category_id", columnList = "category_id"),
           @Index(name = "idx_transaction_account_id", columnList = "account_id")
       })
@Data
@NoArgsConstructor
@AllArgsConstructor
@org.hibernate.annotations.Where(clause = "is_deleted = false")
public class Transaction {

    @Column(name = "is_deleted", nullable = false)
    private Boolean isDeleted = false;


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "transaction_hash", nullable = false, length = 255)
    private String transactionHash;
    
    
    @Column(name = "transaction_datetime", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime transactionDateTime;
    
    @Column(name = "description", columnDefinition = "TEXT")
    private String description;
    
    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;
    
    @Column(name = "reference_number", length = 100)
    private String referenceNumber;

    @Column(name = "debit_amount", precision = 15, scale = 2)
    private BigDecimal debitAmount;
    
    @Column(name = "credit_amount", precision = 15, scale = 2)
    private BigDecimal creditAmount;
    
    @Column(name = "upload_summary_id")
    private Long uploadSummaryId;
    
    @Column(name = "uploaded_at")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime uploadedAt;
    
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;
    
    @UpdateTimestamp
    @Column(name = "updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private SpendCategory category;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    @JsonIgnore
    private Account account;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;
    
    @Column(name = "is_expense", nullable = false)
    private Boolean isExpense = true;
    
    @Column(name = "is_income", nullable = false)
    private Boolean isIncome = false;
    
    @Column(name = "auto_categorized", nullable = false)
    private Boolean autoCategorized = false;
    
    @Column(name = "categorization_keyword", length = 100)
    private String categorizationKeyword;
}