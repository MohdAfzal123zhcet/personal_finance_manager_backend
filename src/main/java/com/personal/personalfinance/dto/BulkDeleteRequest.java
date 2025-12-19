package com.personal.personalfinance.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public class BulkDeleteRequest {
    
    @NotNull(message = "Transaction IDs cannot be null")
    @NotEmpty(message = "At least one transaction ID is required")
    private List<Long> transactionIds;
    
    public BulkDeleteRequest() {
    }
    
    public BulkDeleteRequest(List<Long> transactionIds) {
        this.transactionIds = transactionIds;
    }
    
    public List<Long> getTransactionIds() {
        return transactionIds;
    }
    
    public void setTransactionIds(List<Long> transactionIds) {
        this.transactionIds = transactionIds;
    }
}