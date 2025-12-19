package com.personal.personalfinance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionDTO {
    
    private Long id;
    private String transactionHash;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime transactionDateTime;
    private String description;
    private String remarks;
    private String referenceNumber;
    private BigDecimal debitAmount;
    private BigDecimal creditAmount;
    private Long uploadSummaryId;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime uploadedAt;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;
    private Boolean isExpense;
    private Boolean isIncome;
    
    // Auto-categorization information
    private Boolean autoCategorized;
    private String categorizationKeyword;
    
    // Category information (without circular reference)
    private Long categoryId;
    private String categoryName;
    private String categoryIcon;
    private String categoryColor;
    private Boolean categoryIsActive;
    
    // Account information (without circular reference)
    private Long accountId;
    private String accountNumber;
    private String accountName;
    private String bankName;

    // Transaction source information
    private String transactionSource;
}