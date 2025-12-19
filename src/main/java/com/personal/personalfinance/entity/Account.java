package com.personal.personalfinance.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "accounts")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Account {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false, length = 100)
    private String name;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;
    
    @Column(name = "account_number", length = 50)
    private String accountNumber;
    
    @Column(name = "bank_name", length = 100)
    private String bankName;
    
    @Column(name = "initial_balance", precision = 15, scale = 2)
    private BigDecimal initialBalance;
    
    @Column(nullable = false, length = 3)
    private String currency = "INR";
    
    @Column(name = "is_active")
    private Boolean isActive = true;

    @Column(name = "is_system_account")
    private Boolean isSystemAccount = false;

    @Column(columnDefinition = "TEXT")
    private String description;
    
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "last_transaction_date")
    private LocalDate lastTransactionDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;
    
    // Default column mapping template for this account
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_column_mapping_id")
    @JsonIgnore
    private ColumnMapping defaultColumnMapping;
    
    // One-to-Many relationship with transactions
    @OneToMany(mappedBy = "account", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JsonIgnore
    private List<Transaction> transactions;
    
    
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
    
    // Helper method to calculate current balance
    @JsonIgnore
    public BigDecimal getCurrentBalance() {
        // Prevent circular reference by checking if transactions are initialized
        if (transactions == null) {
            return initialBalance != null ? initialBalance : BigDecimal.ZERO;
        }
        
        // Additional check to prevent lazy loading during serialization
        try {
            if (transactions.isEmpty()) {
                return initialBalance != null ? initialBalance : BigDecimal.ZERO;
            }
        } catch (Exception e) {
            // If transactions can't be accessed (lazy loading issue), return initial balance
            return initialBalance != null ? initialBalance : BigDecimal.ZERO;
        }
        
        BigDecimal currentBalance = initialBalance != null ? initialBalance : BigDecimal.ZERO;
        
        for (Transaction transaction : transactions) {
            if (transaction.getCreditAmount() != null) {
                currentBalance = currentBalance.add(transaction.getCreditAmount());
            }
            if (transaction.getDebitAmount() != null) {
                currentBalance = currentBalance.subtract(transaction.getDebitAmount());
            }
        }
        
        return currentBalance;
    }
}