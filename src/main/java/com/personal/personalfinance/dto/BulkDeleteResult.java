package com.personal.personalfinance.dto;

import java.util.List;

public class BulkDeleteResult {
    
    private int successCount;
    private int failedCount;
    private List<String> errorMessages;
    private List<Long> deletedTransactionIds;
    
    public BulkDeleteResult() {
    }
    
    public BulkDeleteResult(int successCount, int failedCount, List<String> errorMessages, List<Long> deletedTransactionIds) {
        this.successCount = successCount;
        this.failedCount = failedCount;
        this.errorMessages = errorMessages;
        this.deletedTransactionIds = deletedTransactionIds;
    }
    
    public int getSuccessCount() {
        return successCount;
    }
    
    public void setSuccessCount(int successCount) {
        this.successCount = successCount;
    }
    
    public int getFailedCount() {
        return failedCount;
    }
    
    public void setFailedCount(int failedCount) {
        this.failedCount = failedCount;
    }
    
    public List<String> getErrorMessages() {
        return errorMessages;
    }
    
    public void setErrorMessages(List<String> errorMessages) {
        this.errorMessages = errorMessages;
    }
    
    public List<Long> getDeletedTransactionIds() {
        return deletedTransactionIds;
    }
    
    public void setDeletedTransactionIds(List<Long> deletedTransactionIds) {
        this.deletedTransactionIds = deletedTransactionIds;
    }
}