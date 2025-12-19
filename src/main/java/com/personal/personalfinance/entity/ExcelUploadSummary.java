package com.personal.personalfinance.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "excel_upload_summaries")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExcelUploadSummary {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false)
    private String fileName;
    
    @Column(name = "total_deposits", precision = 15, scale = 2)
    private BigDecimal totalDeposits;
    
    @Column(name = "total_withdrawals", precision = 15, scale = 2)
    private BigDecimal totalWithdrawals;
    
    @Column(name = "transaction_count")
    private Integer transactionCount;
    
    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;
    
    @Column(name = "user_id", nullable = false)
    private Long userId;
    
    @Column(name = "imported_records")
    private Integer importedRecords;
    
    @Column(name = "duplicate_records")
    private Integer duplicateRecords;
    
    @Column(name = "error_records")
    private Integer errorRecords;
    
    @PrePersist
    protected void onCreate() {
        uploadedAt = LocalDateTime.now();
    }
}