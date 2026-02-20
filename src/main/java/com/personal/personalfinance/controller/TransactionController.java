package com.personal.personalfinance.controller;

import com.personal.personalfinance.dto.ImportResultDTO;
import com.personal.personalfinance.dto.TransactionDTO;
import com.personal.personalfinance.dto.ColumnMappingDTO;
import com.personal.personalfinance.dto.ExcelPreviewDTO;
import com.personal.personalfinance.dto.PDFPreviewDTO;
import com.personal.personalfinance.dto.BulkDeleteRequest;
import com.personal.personalfinance.dto.BulkDeleteResult;
import com.personal.personalfinance.dto.AccountDTO;
import com.personal.personalfinance.service.AccountService;
import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.service.TransactionService;
import com.personal.personalfinance.service.TransactionImportService;
import com.personal.personalfinance.service.UniversalExcelParserService;
import com.personal.personalfinance.service.PDFParserService;
import com.personal.personalfinance.service.OllamaVisionParserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
public class TransactionController {
    
    
    private final TransactionService transactionService;
    private final TransactionImportService transactionImportService;
    private final UniversalExcelParserService universalExcelParserService;
    private final AccountService accountService;
    private final ObjectMapper objectMapper;
    private final PDFParserService pdfParserService;
    private final OllamaVisionParserService ollamaVisionParserService;
    
    // Note: Old hardcoded upload endpoint removed - using upload-with-mapping for generic column mapping
    
    @GetMapping
    public ResponseEntity<List<TransactionDTO>> getAllTransactions(
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String financialYear) {
        try {
            System.out.println("🔍 [CONTROLLER DEBUG] getAllTransactions called with month: " + month + ", year: " + year + ", financialYear: " + financialYear);
            
            List<TransactionDTO> transactions;
            
            // If no parameters provided, return all transactions (for "All Time" filter)
            if (month == null && year == null && financialYear == null) {
                System.out.println("🔍 [CONTROLLER DEBUG] Calling getAllTransactionsDTO (no parameters)");
                transactions = transactionService.getAllTransactionsDTO();
            } else if (financialYear != null) {
                // Financial year filtering takes priority
                System.out.println("🔍 [CONTROLLER DEBUG] Calling getTransactionsByFinancialYearDTO with FY: " + financialYear);
                transactions = transactionService.getTransactionsByFinancialYearDTO(financialYear);
            } else {
                // Use provided month/year parameters (can be partial - month only, year only, or both)
                System.out.println("🔍 [CONTROLLER DEBUG] Calling getTransactionsByPeriodDTO with month: " + month + ", year: " + year);
                transactions = transactionService.getTransactionsByPeriodDTO(month, year);
            }
            
            System.out.println("🔍 [CONTROLLER DEBUG] Returning " + transactions.size() + " transactions");
            
            return ResponseEntity.ok(transactions);
        } catch (Exception e) {
            System.out.println("Error fetching transactions. Month: " + month + ", Year: " + year + ", FinancialYear: " + financialYear + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/account/{accountNumber}")
    public ResponseEntity<List<TransactionDTO>> getTransactionsByAccount(
            @PathVariable String accountNumber) {
        try {
            List<TransactionDTO> transactions = transactionService.getTransactionsByAccountNumberDTO(accountNumber);
            return ResponseEntity.ok(transactions);
        } catch (Exception e) {
            System.out.println("Error fetching transactions for account: " + accountNumber + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/analytics")
    public ResponseEntity<List<TransactionDTO>> getTransactionsForAnalytics(
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        try {
            List<TransactionDTO> transactions;
            
            if (month != null || year != null) {
                transactions = transactionService.getTransactionsByPeriodDTO(month, year);
            } else {
                transactions = transactionService.getAllTransactionsDTO();
            }
            
            return ResponseEntity.ok(transactions);
        } catch (Exception e) {
            System.out.println("Error fetching transactions for analytics. Month: " + month + ", Year: " + year + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/search")
    public ResponseEntity<List<TransactionDTO>> searchTransactions(
            @RequestParam(required = false) String description,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean includeUncategorized) {
        try {
            System.out.println("Search request - description: '" + description + "', minAmount: " + minAmount + ", maxAmount: " + maxAmount + ", month: " + month + ", year: " + year + ", categoryId: " + categoryId + ", includeUncategorized: " + includeUncategorized);
            
            List<TransactionDTO> transactions = transactionService.searchTransactionsByUserDTO(
                    description, minAmount, maxAmount, month, year, categoryId, includeUncategorized);
            
            System.out.println("Search completed - found " + transactions.size() + " transactions");
            return ResponseEntity.ok(transactions);
        } catch (Exception e) {
            System.out.println("Error searching transactions. Description: '" + description + "', minAmount: " + minAmount + ", maxAmount: " + maxAmount + ", month: " + month + ", year: " + year + ", categoryId: " + categoryId + ", includeUncategorized: " + includeUncategorized + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @PutMapping("/{id}/category/{categoryId}")
    public ResponseEntity<?> assignCategoryToTransaction(
            @PathVariable Long id, 
            @PathVariable Long categoryId) {
        try {
            TransactionDTO transaction = transactionService.assignCategoryToTransactionDTO(id, categoryId);
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid category assignment: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error assigning category " + categoryId + " to transaction " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @PostMapping("/bulk-assign-category")
    public ResponseEntity<?> bulkAssignCategoryToTransactions(@RequestBody BulkCategoryAssignmentRequest request) {
        System.out.println("Received bulk category assignment request: " + request.getTransactionIds().size() + " transactions to category " + request.getCategoryId());
        
        try {
            if (request.getTransactionIds() == null || request.getTransactionIds().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "At least one transaction ID is required"));
            }
            
            if (request.getCategoryId() == null || request.getCategoryId() <= 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "Valid category ID is required"));
            }
            
            BulkCategoryAssignmentResult result = transactionService.bulkAssignCategoryToTransactions(
                    request.getTransactionIds(), request.getCategoryId());
            
            System.out.println("Bulk category assignment completed: " + result.getSuccessCount() + " successful, " + result.getFailedCount() + " failed");
            
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid bulk category assignment: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error in bulk category assignment for category " + request.getCategoryId() + " and " + request.getTransactionIds().size() + " transactions: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to process bulk category assignment: " + e.getMessage()));
        }
    }
    
    @PostMapping("/bulk-delete")
    public ResponseEntity<?> bulkDeleteTransactions(@RequestBody BulkDeleteRequest request) {
        System.out.println("Received bulk delete request: " + request.getTransactionIds().size() + " transactions");
        
        try {
            if (request.getTransactionIds() == null || request.getTransactionIds().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "At least one transaction ID is required"));
            }
            
            BulkDeleteResult result = transactionService.bulkDeleteTransactions(request.getTransactionIds());
            
            System.out.println("Bulk delete completed: " + result.getSuccessCount() + " successful, " + result.getFailedCount() + " failed");
            
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid bulk delete: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error in bulk delete for " + request.getTransactionIds().size() + " transactions: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to process bulk delete: " + e.getMessage()));
        }
    }
    
    @DeleteMapping("/{id}/category")
    public ResponseEntity<?> removeCategoryFromTransaction(@PathVariable Long id) {
        try {
            TransactionDTO transaction = transactionService.removeCategoryFromTransactionDTO(id);
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid category removal: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error removing category from transaction " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @PutMapping("/{id}/expense-status")
    public ResponseEntity<?> toggleExpenseStatus(
            @PathVariable Long id, 
            @RequestBody ExpenseToggleRequest request) {
        
        System.out.println("Received expense toggle request for transaction " + id + " with isExpense: " + request.isExpense());
        
        try {
            TransactionDTO transaction = transactionService.updateExpenseStatusDTO(id, request.isExpense());
            
            System.out.println("Successfully processed expense toggle for transaction " + id + ". Updated isExpense to: " + transaction.getIsExpense());
            
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid expense status update for transaction " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating expense status for transaction " + id + " with isExpense " + request.isExpense() + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @PutMapping("/{id}/income-status")
    public ResponseEntity<?> toggleIncomeStatus(
            @PathVariable Long id, 
            @RequestBody IncomeToggleRequest request) {
        
        System.out.println("Received income toggle request for transaction " + id + " with isIncome: " + request.isIncome());
        
        try {
            TransactionDTO transaction = transactionService.updateIncomeStatusDTO(id, request.isIncome());
            
            System.out.println("Successfully processed income toggle for transaction " + id + ". Updated isIncome to: " + transaction.getIsIncome());
            
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid income status update for transaction " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating income status for transaction " + id + " with isIncome " + request.isIncome() + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    public static class ExpenseToggleRequest {
        private boolean isExpense;

        public boolean isExpense() { return isExpense; }
        public void setIsExpense(boolean expense) { isExpense = expense; }
    }
    
    public static class IncomeToggleRequest {
        private boolean isIncome;

        public boolean isIncome() { return isIncome; }
        public void setIsIncome(boolean income) { isIncome = income; }
    }
    
    
    @PostMapping("/manual")
    public ResponseEntity<?> createManualTransaction(@RequestBody ManualTransactionRequest request) {
        System.out.println("Creating manual transaction: amount=" + request.getAmount() + ", type=" + request.getType() + ", date=" + request.getDate());
        
        try {
            if (request.getAmount() == null || request.getAmount().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "Amount is required and must be greater than 0"));
            }
            
            if (request.getType() == null || (!request.getType().equalsIgnoreCase("income") && !request.getType().equalsIgnoreCase("expense"))) {
                return ResponseEntity.badRequest().body(Map.of("error", "Type must be either 'income' or 'expense'"));
            }
            
            if (request.getDate() == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "Date is required"));
            }
            
            TransactionDTO transaction = transactionService.createManualTransactionDTO(request);
            
            System.out.println("Successfully created manual transaction with ID: " + transaction.getId());
            
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid manual transaction request: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error creating manual transaction: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to create manual transaction: " + e.getMessage()));
        }
    }
    
    @PutMapping("/{id}/remarks")
    public ResponseEntity<?> updateTransactionRemarks(
            @PathVariable Long id, 
            @RequestBody RemarksUpdateRequest request) {
        
        System.out.println("Updating remarks for transaction " + id + " to: " + request.getRemarks());
        
        try {
            TransactionDTO transaction = transactionService.updateTransactionRemarksDTO(id, request.getRemarks());
            
            System.out.println("Successfully updated remarks for transaction " + id);
            
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid remarks update request for transaction " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating remarks for transaction " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to update transaction remarks: " + e.getMessage()));
        }
    }
    
    public static class ManualTransactionRequest {
        private java.math.BigDecimal amount;
        private String type; // "income" or "expense"
        private java.time.LocalDate date;
        private String description;
        private String remarks; // Added remarks field
        private Long accountId;
        private Long categoryId; // Added categoryId field
        private Boolean isExpense; // Added isExpense field
        private Boolean isIncome; // Added isIncome field

        // Getters and setters
        public java.math.BigDecimal getAmount() { return amount; }
        public void setAmount(java.math.BigDecimal amount) { this.amount = amount; }

        public String getType() { return type; }
        public void setType(String type) { this.type = type; }

        public java.time.LocalDate getDate() { return date; }
        public void setDate(java.time.LocalDate date) { this.date = date; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }

        public Long getAccountId() { return accountId; }
        public void setAccountId(Long accountId) { this.accountId = accountId; }

        public Long getCategoryId() { return categoryId; }
        public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }

        public Boolean getIsExpense() { return isExpense; }
        public void setIsExpense(Boolean isExpense) { this.isExpense = isExpense; }

        public Boolean getIsIncome() { return isIncome; }
        public void setIsIncome(Boolean isIncome) { this.isIncome = isIncome; }
    }
    
    public static class RemarksUpdateRequest {
        private String remarks;
        
        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteTransaction(@PathVariable Long id) {
        System.out.println("Received request to delete transaction with ID: " + id);
        
        try {
            transactionService.deleteManualTransaction(id);
            
            System.out.println("Successfully deleted transaction with ID: " + id);
            return ResponseEntity.ok(Map.of("message", "Transaction deleted successfully"));
        } catch (IllegalArgumentException e) {
            System.out.println("Failed to delete transaction " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error deleting transaction " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to delete transaction: " + e.getMessage()));
        }
    }
    
    @PutMapping("/{id}")
    public ResponseEntity<?> updateTransaction(@PathVariable Long id, @RequestBody ManualTransactionRequest request) {
        System.out.println("Received request to update transaction with ID: " + id);
        
        try {
            TransactionDTO transaction = transactionService.updateManualTransactionDTO(id, request);
            
            System.out.println("Successfully updated transaction with ID: " + id);
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Failed to update transaction " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating transaction " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update transaction: " + e.getMessage()));
        }
    }
    
    @PutMapping("/{id}/comprehensive")
    public ResponseEntity<?> updateTransactionComprehensive(@PathVariable Long id, @RequestBody ComprehensiveUpdateRequest request) {
        System.out.println("Received comprehensive update request for transaction ID: " + id);
        
        try {
            TransactionDTO transaction = transactionService.updateTransactionComprehensiveDTO(id, request);
            
            System.out.println("Successfully updated transaction comprehensively with ID: " + id);
            return ResponseEntity.ok(transaction);
        } catch (IllegalArgumentException e) {
            System.out.println("Failed to update transaction comprehensively " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating transaction comprehensively " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update transaction: " + e.getMessage()));
        }
    }
    
    public static class ComprehensiveUpdateRequest {
        private Long categoryId;
        private String remarks;
        private Boolean isExpense;
        private Boolean isIncome;
        // Manual transaction fields
        private java.math.BigDecimal amount;
        private String type;
        private java.time.LocalDate date;
        private String description;
        private Long accountId;
        
        // Getters and setters
        public Long getCategoryId() { return categoryId; }
        public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
        
        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }
        
        public Boolean getIsExpense() { return isExpense; }
        public void setIsExpense(Boolean isExpense) { this.isExpense = isExpense; }
        
        public Boolean getIsIncome() { return isIncome; }
        public void setIsIncome(Boolean isIncome) { this.isIncome = isIncome; }
        
        public java.math.BigDecimal getAmount() { return amount; }
        public void setAmount(java.math.BigDecimal amount) { this.amount = amount; }
        
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        
        public java.time.LocalDate getDate() { return date; }
        public void setDate(java.time.LocalDate date) { this.date = date; }
        
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        
        public Long getAccountId() { return accountId; }
        public void setAccountId(Long accountId) { this.accountId = accountId; }
    }
    
    public static class BulkCategoryAssignmentRequest {
        private List<Long> transactionIds;
        private Long categoryId;
        
        public List<Long> getTransactionIds() { return transactionIds; }
        public void setTransactionIds(List<Long> transactionIds) { this.transactionIds = transactionIds; }
        
        public Long getCategoryId() { return categoryId; }
        public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    }
    
    public static class BulkCategoryAssignmentResult {
        private int successCount;
        private int failedCount;
        private List<String> errorMessages;
        private List<TransactionDTO> updatedTransactions;
        
        public BulkCategoryAssignmentResult() {
            this.errorMessages = new ArrayList<>();
            this.updatedTransactions = new ArrayList<>();
        }
        
        public int getSuccessCount() { return successCount; }
        public void setSuccessCount(int successCount) { this.successCount = successCount; }
        
        public int getFailedCount() { return failedCount; }
        public void setFailedCount(int failedCount) { this.failedCount = failedCount; }
        
        public List<String> getErrorMessages() { return errorMessages; }
        public void setErrorMessages(List<String> errorMessages) { this.errorMessages = errorMessages; }
        
        public List<TransactionDTO> getUpdatedTransactions() { return updatedTransactions; }
        public void setUpdatedTransactions(List<TransactionDTO> updatedTransactions) { this.updatedTransactions = updatedTransactions; }
    }
    
    // New endpoints for Universal Excel Parser with Column Mapping
    
    /**
     * Preview Excel File Endpoint - Universal Excel Parser Preview Generation
     * 
     * This endpoint provides a preview of Excel bank statement files before import,
     * allowing users to validate file structure and data before committing to import.
     * Part of the Universal Excel Parser system that supports multiple bank formats.
     * 
     * @param file MultipartFile containing the Excel bank statement (.xls or .xlsx)
     * @param accountId Long identifier for the target account to associate transactions with
     * @return ResponseEntity<ExcelPreviewDTO> containing preview data including:
     *         - Detected sheet information
     *         - Sample transaction rows for validation
     *         - Column headers and structure analysis
     *         - Error details if file parsing fails
     * 
     * HTTP Method: POST
     * Content-Type: multipart/form-data (required for file upload)
     * File Size Limit: 10MB (configured in application properties)
     * Supported Formats: .xls, .xlsx Excel files
     * 
     * Success Response: 200 OK with ExcelPreviewDTO
     * Error Responses: 
     *   - 400 Bad Request: Empty file or invalid format
     *   - 500 Internal Server Error: Processing failure
     * 
     * Security: Requires JWT authentication via Authorization header
     * Usage: Called by frontend before actual transaction import to validate file structure
     */
    @PostMapping(value = "/preview-excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ExcelPreviewDTO> previewExcelFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accountId") Long accountId) {

        // Log incoming request for debugging
        System.out.println("🔍 Excel preview request - File: " + file.getOriginalFilename() + ", Account ID: " + accountId);

        // Validate file is not empty
        if (file.isEmpty()) return ResponseEntity.badRequest().build();

        // Validate file extension is Excel format (.xls or .xlsx)
        String fileName = file.getOriginalFilename();
        if (fileName == null || (!fileName.toLowerCase().endsWith(".xls") && !fileName.toLowerCase().endsWith(".xlsx"))) {
            return ResponseEntity.badRequest().build();
        }

        try {
            // Generate preview using universal Excel parser service with account-aware logic
            // The service will automatically check for account-specific column mapping
            ExcelPreviewDTO preview = universalExcelParserService.generatePreview(file, accountId);
            return ResponseEntity.ok(preview);
        } catch (Exception e) {
            // Log error and return internal server error response
            System.out.println("Error generating Excel preview: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    /**
     * Universal Excel Transaction Import with Custom Column Mapping
     * 
     * This endpoint allows importing transactions from any Excel format by accepting
     * a custom column mapping configuration from the frontend. This enables support
     * for bank statements from any bank, not just the pre-configured parsers.
     * 
     * @param file The Excel file (.xls/.xlsx) containing bank statement data
     * @param accountId The target account ID for the transactions
     * @param columnMappingJson JSON string containing field mappings and configuration:
     *                          - fieldMappings: Maps Excel columns to transaction fields
     *                          - dateFormats: Date parsing patterns for each date field
     *                          - headerRowIndex: Which row contains the column headers
     *                          - dataStartRowIndex: First row containing actual data
     *                          - templateName: Optional name for saving this mapping
     * 
     * @return ImportResultDTO with detailed statistics:
     *         - totalRecords: Total rows processed from Excel
     *         - importedRecords: Successfully imported new transactions  
     *         - duplicateRecords: Transactions skipped due to duplicates (SHA-256 hash)
     *         - failedRecords: Transactions that failed validation/parsing
     *         - message: Human-readable summary of the operation
     * 
     * Flow:
     * 1. Validate request parameters (file, account, mapping)
     * 2. Parse column mapping JSON configuration
     * 3. Delegate to TransactionImportService for processing
     * 4. Return detailed import statistics
     * 
     * Error Handling:
     * - Returns 400 Bad Request for invalid parameters or mapping
     * - Returns 422 Unprocessable Entity if no records could be imported
     * - Returns 500 Internal Server Error for processing failures
     * - All errors include ImportResultDTO with zero stats and error message
     */
    @PostMapping(value = "/upload-with-mapping", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResultDTO> importTransactionsWithMapping(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accountId") Long accountId,
            @RequestParam("columnMapping") String columnMappingJson) {
        
        System.out.println("Received file for import with column mapping: " + file.getOriginalFilename() + " for account ID: " + accountId);
        
        // Validate account ID parameter
        if (accountId == null || accountId <= 0) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Please select a valid account")
                    .totalRecords(0)
                    .importedRecords(0)
                    .duplicateRecords(0)
                    .failedRecords(0)
                    .build();
            return ResponseEntity.badRequest().body(errorResult);
        }
        
        // Validate file is not empty
        if (file.isEmpty()) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Please select a file to upload")
                    .totalRecords(0)
                    .importedRecords(0)
                    .duplicateRecords(0)
                    .failedRecords(0)
                    .build();
            return ResponseEntity.badRequest().body(errorResult);
        }
        
        // Validate file format (Excel only)
        String fileName = file.getOriginalFilename();
        if (fileName == null || (!fileName.toLowerCase().endsWith(".xls") &&
                                 !fileName.toLowerCase().endsWith(".xlsx") &&
                                 !fileName.toLowerCase().endsWith(".pdf"))) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Invalid file format. Please upload an Excel file (.xls, .xlsx) or PDF file (.pdf)")
                    .totalRecords(0)
                    .importedRecords(0)
                    .duplicateRecords(0)
                    .failedRecords(0)
                    .build();
            return ResponseEntity.badRequest().body(errorResult);
        }
        
        try {
            // Parse and validate column mapping JSON from frontend
            ColumnMappingDTO columnMapping = parseColumnMappingJson(columnMappingJson);

            // Ensure required fields are mapped (Transaction Date, Description, Amount)
            if (!columnMapping.isComplete()) {
                ImportResultDTO errorResult = ImportResultDTO.builder()
                        .message("Column mapping is incomplete. Please map required fields: Transaction Date, Description, and at least one Amount field.")
                        .totalRecords(0)
                        .importedRecords(0)
                        .duplicateRecords(0)
                        .failedRecords(0)
                        .build();
                return ResponseEntity.badRequest().body(errorResult);
            }

            ImportResultDTO result;

            // Route to appropriate parser based on file type
            if (fileName.toLowerCase().endsWith(".pdf")) {
                System.out.println("Processing PDF file with column mapping");
                // For PDF files, use the PDF parser service with mapping
                result = transactionImportService.importPDFTransactionsWithMapping(file, accountId, columnMapping);
            } else {
                System.out.println("Processing Excel file with column mapping");
                // For Excel files, use the existing Excel parser service
                result = transactionImportService.importTransactionsWithMapping(file, accountId, columnMapping);
            }

            // Return results with appropriate HTTP status
            // 200 OK: Some records imported or duplicates found (successful processing)
            // 422 Unprocessable Entity: No records could be imported (file processed but no usable data)
            if (result.getImportedRecords() > 0 || result.getDuplicateRecords() > 0) {
                return ResponseEntity.ok(result);
            } else {
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(result);
            }

        } catch (Exception e) {
            System.out.println("Error importing transactions with column mapping: " + e.getMessage());
            // Return 500 Internal Server Error for unexpected processing failures
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Error processing file: " + e.getMessage())
                    .totalRecords(0)
                    .importedRecords(0)
                    .duplicateRecords(0)
                    .failedRecords(0)
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResult);
        }
    }
    
    /**
     * Parse column mapping JSON string into DTO object
     * 
     * The column mapping JSON contains the frontend's mapping configuration:
     * - fieldMappings: Maps Excel column indexes to transaction field names
     * - dateFormats: Date parsing patterns for date fields
     * - headerRowIndex: Row number containing column headers
     * - dataStartRowIndex: First row with actual transaction data
     * - templateName: Optional name for saving this mapping configuration
     * 
     * @param columnMappingJson JSON string from frontend
     * @return ColumnMappingDTO parsed object
     * @throws IllegalArgumentException if JSON is malformed
     */
    private ColumnMappingDTO parseColumnMappingJson(String columnMappingJson) {
        try {
            System.out.println("Parsing column mapping JSON: " + columnMappingJson);
            return objectMapper.readValue(columnMappingJson, ColumnMappingDTO.class);
        } catch (Exception e) {
            System.out.println("Error parsing column mapping JSON: " + e.getMessage());
            throw new IllegalArgumentException("Invalid column mapping JSON format: " + e.getMessage());
        }
    }

    @PostMapping(value = "/check-pdf-password", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> checkPDFPassword(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file provided"));
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase().endsWith(".pdf")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid file format. Please upload a PDF file"));
        }

        try {
            boolean isPasswordProtected = pdfParserService.isPDFPasswordProtected(file);
            return ResponseEntity.ok(Map.of("passwordRequired", isPasswordProtected));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Error checking PDF: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/upload-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResultDTO> importPDFTransactions(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accountId") Long accountId,
            @RequestParam(value = "password", required = false) String password) {

        if (accountId == null || accountId <= 0) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Please select a valid account")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0)
                    .build();
            return ResponseEntity.badRequest().body(errorResult);
        }

        if (file.isEmpty()) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Please select a file to upload")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0)
                    .build();
            return ResponseEntity.badRequest().body(errorResult);
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase().endsWith(".pdf")) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Invalid file format. Please upload a PDF file")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0)
                    .build();
            return ResponseEntity.badRequest().body(errorResult);
        }

        try {
            List<TransactionDTO> transactions = pdfParserService.parsePDFFile(file, password);
            ImportResultDTO result = transactionService.importParsedTransactions(transactions, accountId);

            if (result.getImportedRecords() > 0 || result.getDuplicateRecords() > 0) {
                return ResponseEntity.ok(result);
            } else {
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(result);
            }

        } catch (Exception e) {
            ImportResultDTO errorResult = ImportResultDTO.builder()
                    .message("Error processing PDF: " + e.getMessage())
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0)
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResult);
        }
    }

    @PostMapping(value = "/preview-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> previewPDFFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accountId") Long accountId,
            @RequestParam(value = "password", required = false) String password) {
// TODO Step 1: Check for password protection
        // TODO Step 2: Identify headers with probability and return header with line numbers

        // TODO Step 1: Check for password protection
        // If PDF is password protected, return response to UI which will prompt for password
        try {
            boolean passwordRequired = pdfParserService.isPDFPasswordProtected(file);
            
            if (passwordRequired && (password == null || password.trim().isEmpty())) {
                // Return password required response
                Map<String, Object> response = Map.of(
                    "passwordRequired", true,
                    "message", "This PDF is password protected. Please provide the password."
                );
                return ResponseEntity.ok(response);
            }
            
            // TODO Step 2: Identify headers with probability and return header with line numbers
            PDFPreviewDTO preview = pdfParserService.generatePDFPreview(file, password);
            
            // Build minimal response with headers and line numbers
            Map<String, Object> response = new HashMap<>();
            response.put("passwordRequired", false);
            response.put("headers", preview.getHeaders());
            response.put("headerLineNumbers", preview.getSuggestedHeaderRows());
            response.put("previewData", preview.getPreviewRows());
            response.put("totalRows", preview.getTotalRows());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            // Simple error handling
            Map<String, String> errorResponse = Map.of(
                "error", "PROCESSING_ERROR",
                "message", "Failed to process PDF: " + e.getMessage()
            );
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    // ==================== IMAGE UPLOAD ENDPOINTS (Ollama Vision) ====================

    @PostMapping(value = "/preview-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> previewImageStatement(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accountId") Long accountId) {

        if (!ollamaVisionParserService.isAvailable()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "AI_NOT_AVAILABLE", "message", "Ollama Vision AI is not running. Please start Ollama."));
        }

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "NO_FILE", "message", "Please select an image file"));
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !isImageFile(fileName)) {
            return ResponseEntity.badRequest().body(Map.of("error", "INVALID_FORMAT",
                    "message", "Invalid file format. Please upload a JPG, JPEG, or PNG image"));
        }

        try {
            OllamaVisionParserService.ExtractionResult result = ollamaVisionParserService.extractFromImage(file);

            List<String> headers = List.of("Date", "Description", "Amount", "Type");
            List<List<String>> previewData = new ArrayList<>();
            for (OllamaVisionParserService.TransactionRow row : result.getTransactions()) {
                previewData.add(List.of(
                        row.getDate() != null ? row.getDate() : "",
                        row.getDescription() != null ? row.getDescription() : "",
                        row.getAmount() != null ? row.getAmount() : "",
                        row.getType() != null ? row.getType() : "DR"
                ));
            }

            Map<String, Object> response = new HashMap<>();
            response.put("passwordRequired", false);
            response.put("headers", headers);
            response.put("headerLineNumbers", List.of());
            response.put("previewData", previewData);
            response.put("totalRows", previewData.size());
            response.put("source", "OLLAMA_VISION");

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "PROCESSING_ERROR", "message", "Failed to process image: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResultDTO> importImageStatement(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accountId") Long accountId) {

        if (!ollamaVisionParserService.isAvailable()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ImportResultDTO.builder()
                    .message("Ollama Vision AI is not running. Please start Ollama.")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0).build());
        }

        if (accountId == null || accountId <= 0) {
            return ResponseEntity.badRequest().body(ImportResultDTO.builder()
                    .message("Please select a valid account")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0).build());
        }

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(ImportResultDTO.builder()
                    .message("Please select a file to upload")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0).build());
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !isImageFile(fileName)) {
            return ResponseEntity.badRequest().body(ImportResultDTO.builder()
                    .message("Invalid file format. Please upload a JPG, JPEG, or PNG image")
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0).build());
        }

        try {
            OllamaVisionParserService.ExtractionResult result = ollamaVisionParserService.extractFromImage(file);

            // Convert AI extraction results to TransactionDTOs
            List<TransactionDTO> transactions = convertAIResultToTransactionDTOs(result, fileName);

            ImportResultDTO importResult = transactionService.importParsedTransactions(transactions, accountId);

            if (importResult.getImportedRecords() > 0 || importResult.getDuplicateRecords() > 0) {
                return ResponseEntity.ok(importResult);
            } else {
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(importResult);
            }

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ImportResultDTO.builder()
                    .message("Error processing image: " + e.getMessage())
                    .totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0).build());
        }
    }

    private boolean isImageFile(String fileName) {
        String lower = fileName.toLowerCase();
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png");
    }

    private List<TransactionDTO> convertAIResultToTransactionDTOs(
            OllamaVisionParserService.ExtractionResult result, String fileName) {
        List<TransactionDTO> dtos = new ArrayList<>();

        for (OllamaVisionParserService.TransactionRow row : result.getTransactions()) {
            try {
                TransactionDTO dto = new TransactionDTO();
                dto.setDescription(row.getDescription());
                dto.setTransactionSource(fileName);

                // Parse date
                if (row.getDate() != null) {
                    java.time.LocalDate date = parseFlexibleDate(row.getDate());
                    if (date != null) {
                        dto.setTransactionDateTime(date.atStartOfDay());
                    }
                }

                // Parse amount and set debit/credit
                if (row.getAmount() != null) {
                    String amountStr = row.getAmount().replaceAll("[^\\d.]", "");
                    BigDecimal amount = new BigDecimal(amountStr);
                    boolean isCredit = "CR".equalsIgnoreCase(row.getType());

                    if (isCredit) {
                        dto.setCreditAmount(amount);
                        dto.setIsExpense(false);
                        dto.setIsIncome(true);
                    } else {
                        dto.setDebitAmount(amount);
                        dto.setIsExpense(true);
                        dto.setIsIncome(false);
                    }
                }

                if (dto.getTransactionDateTime() != null) {
                    dtos.add(dto);
                }
            } catch (Exception e) {
                System.out.println("[Image Upload] Skipping row: " + e.getMessage());
            }
        }

        return dtos;
    }

    private java.time.LocalDate parseFlexibleDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) return null;
        String[] formats = {"dd/MM/yyyy", "dd-MM-yyyy", "dd/MM/yy", "dd-MM-yy", "yyyy-MM-dd", "MM/dd/yyyy"};
        for (String fmt : formats) {
            try {
                return java.time.LocalDate.parse(dateStr, java.time.format.DateTimeFormatter.ofPattern(fmt));
            } catch (Exception ignored) {}
        }
        return null;
    }
}