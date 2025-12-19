package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.ImportResultDTO;
import com.personal.personalfinance.dto.TransactionDTO;
import com.personal.personalfinance.dto.ColumnMappingDTO;
import com.personal.personalfinance.dto.BulkDeleteResult;
import com.personal.personalfinance.dto.PaginatedTransactionResponse;
import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.entity.Account;
import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.entity.ExcelUploadSummary;
import com.personal.personalfinance.repository.TransactionRepository;
import com.personal.personalfinance.repository.CategoryRepository;
import com.personal.personalfinance.repository.ExcelUploadSummaryRepository;
import com.personal.personalfinance.util.AuthUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransactionService {
    
    
    private final TransactionRepository transactionRepository;
    // Note: ExcelParserService removed - using UniversalExcelParserService for generic parsing
    private final UniversalExcelParserService universalExcelParserService;
    private final CategoryRepository categoryRepository;
    private final AccountService accountService;
    private final ExcelUploadSummaryRepository excelUploadSummaryRepository;
    private final AutoCategorizationService autoCategorizationService;
    private final ColumnMappingService columnMappingService;
    
    @Autowired
    private AuthUtils authUtils;
    
    private static final int BATCH_SIZE = 100;
    
    @Transactional
    @Deprecated
    public ImportResultDTO importTransactions(MultipartFile file, Long accountId) {
        // Note: This method used hardcoded bank parsers and has been deprecated
        // Use importTransactionsWithMapping() for generic user-driven column mapping
        throw new UnsupportedOperationException("Hardcoded bank parsing deprecated. Use importTransactionsWithMapping for generic column mapping.");
    }
    
    @Transactional 
    @Deprecated
    public ImportResultDTO importTransactionsOld(MultipartFile file, Long accountId) {
        String fileName = file.getOriginalFilename();
        System.out.println("==> importTransactions(file=" + fileName + ", accountId=" + accountId + ") - starting");
        
        List<String> errors = new ArrayList<>();
        ImportResultDTO.ImportResultDTOBuilder resultBuilder = ImportResultDTO.builder()
                .fileName(fileName)
                .importedAt(LocalDateTime.now());

        try {
            Optional<Account> accountOpt = accountService.getAccountById(accountId);
            if (accountOpt.isEmpty()) {
                errors.add("Account not found with ID: " + accountId);
                return resultBuilder
                        .totalRecords(0)
                        .importedRecords(0)
                        .duplicateRecords(0)
                        .failedRecords(0)
                        .message("Account validation failed")
                        .errors(errors)
                        .build();
            }
            Account account = accountOpt.get();
            
            // Parse transactions using the universal parser (deprecated - column mapping required)
            ColumnMappingDTO basicMapping = new ColumnMappingDTO();
            basicMapping.setHeaderRowIndex(0);
            basicMapping.setDataStartRowIndex(1);
            Map<String, Integer> fieldMappings = new HashMap<>();
            fieldMappings.put("transactionDate", 0);
            fieldMappings.put("description", 1);
            fieldMappings.put("amount", 2);
            basicMapping.setFieldMappings(fieldMappings);
            
            List<TransactionDTO> parsedTransactions = universalExcelParserService.parseWithMapping(file, basicMapping, account.getAccountNumber(), account.getBankName());
            
            if (parsedTransactions.isEmpty()) {
                return resultBuilder
                        .totalRecords(0)
                        .importedRecords(0)
                        .duplicateRecords(0)
                        .failedRecords(0)
                        .message("No valid transactions found in the file")
                        .errors(errors)
                        .build();
            }
            
            String accountNumber = parsedTransactions.get(0).getAccountNumber();
            String bankName = parsedTransactions.get(0).getBankName();
            
            resultBuilder.accountNumber(accountNumber);
            resultBuilder.bankName(bankName);
            resultBuilder.totalRecords(parsedTransactions.size());
            
            Map<String, TransactionDTO> uniqueTransactions = new HashMap<>();
            Set<String> existingHashes = new HashSet<>();
            
            for (TransactionDTO dto : parsedTransactions) {
                String hash = generateTransactionHash(dto, account);
                uniqueTransactions.put(hash, dto);
            }
            
            Set<String> hashesToCheck = uniqueTransactions.keySet();
            existingHashes = transactionRepository.findExistingTransactionHashes(hashesToCheck);
            
            // Create upload summary first to get the ID for linking transactions
            ExcelUploadSummary uploadSummary = null;
            try {
                // Calculate counts for upload summary
                int expectedImportCount = uniqueTransactions.size() - existingHashes.size();
                int expectedDuplicateCount = existingHashes.size();
                
                uploadSummary = saveUploadSummary(parsedTransactions, fileName, expectedImportCount, expectedDuplicateCount, 0);
                System.out.println("Created upload summary with ID: " + uploadSummary.getId() + " for linking transactions");
            } catch (Exception e) {
                System.out.println("Failed to create upload summary for file: " + fileName + ", continuing without summary linkage: " + e.getMessage());
            }
            
            List<Transaction> transactionsToSave = new ArrayList<>();
            int duplicateCount = 0;
            int failedCount = 0;
            
            for (Map.Entry<String, TransactionDTO> entry : uniqueTransactions.entrySet()) {
                String hash = entry.getKey();
                TransactionDTO dto = entry.getValue();
                
                if (existingHashes.contains(hash)) {
                    duplicateCount++;
                    System.out.println("Duplicate transaction found - preserving existing category and expense settings: " + hash);
                } else {
                    try {
                        Transaction transaction = convertToEntity(dto, hash, account, uploadSummary);
                        transactionsToSave.add(transaction);
                        
                        if (transactionsToSave.size() >= BATCH_SIZE) {
                            transactionRepository.saveAll(transactionsToSave);
                            transactionsToSave.clear();
                        }
                    } catch (Exception e) {
                        failedCount++;
                        errors.add("Failed to process transaction: " + e.getMessage());
                        System.out.println("Error processing transaction: " + dto + ": " + e.getMessage());
                    }
                }
            }
            
            if (!transactionsToSave.isEmpty()) {
                transactionRepository.saveAll(transactionsToSave);
            }
            
            int importedCount = uniqueTransactions.size() - duplicateCount - failedCount;
            
            String message = String.format("Import completed: %d imported, %d duplicates, %d failed", 
                    importedCount, duplicateCount, failedCount);
            
            ImportResultDTO result = resultBuilder
                    .importedRecords(importedCount)
                    .duplicateRecords(duplicateCount)
                    .failedRecords(failedCount)
                    .message(message)
                    .errors(errors)
                    .build();
            
            // Update upload summary with final counts if it was created
            if (uploadSummary != null && (importedCount != uploadSummary.getImportedRecords() || failedCount > 0)) {
                try {
                    uploadSummary.setImportedRecords(importedCount);
                    uploadSummary.setDuplicateRecords(duplicateCount);
                    uploadSummary.setErrorRecords(failedCount);
                    excelUploadSummaryRepository.save(uploadSummary);
                    System.out.println("Updated upload summary ID: " + uploadSummary.getId() + " with final counts - imported: " + importedCount + ", duplicates: " + duplicateCount + ", errors: " + failedCount);
                } catch (Exception e) {
                    System.out.println("Failed to update upload summary counts for ID: " + uploadSummary.getId() + ": " + e.getMessage());
                }
            }
            
            System.out.println("<== importTransactions() - completed successfully: " + importedCount + " imported, " + duplicateCount + " duplicates, " + failedCount + " failed");
            return result;
            
        } catch (IOException e) {
            System.out.println("<== importTransactions() - failed reading file: " + fileName + ": " + e.getMessage());
            errors.add("Error reading file: " + e.getMessage());
            return resultBuilder
                    .totalRecords(0)
                    .importedRecords(0)
                    .duplicateRecords(0)
                    .failedRecords(0)
                    .message("Failed to import transactions")
                    .errors(errors)
                    .build();
        }
    }
    
    private String generateTransactionHash(TransactionDTO dto, Account account) {
        String dataToHash = String.format("%s|%s|%s|%s|%s",
                account.getAccountNumber() != null ? account.getAccountNumber() : "",
                dto.getTransactionDateTime() != null ? dto.getTransactionDateTime().toString() : "",
                dto.getDebitAmount() != null ? dto.getDebitAmount().toString() : "0",
                dto.getCreditAmount() != null ? dto.getCreditAmount().toString() : "0",
                dto.getDescription() != null ? dto.getDescription() : ""
        );
        
        return DigestUtils.sha256Hex(dataToHash);
    }
    
    private Transaction convertToEntity(TransactionDTO dto, String hash, Account account, ExcelUploadSummary uploadSummary) {
        Transaction transaction = new Transaction();
        transaction.setTransactionHash(hash);
        // Use account information from the dropdown selection instead of Excel data
        
        // Link to the selected Account entity
        transaction.setAccount(account);

        transaction.setUser(account.getUser());
        transaction.setTransactionDateTime(dto.getTransactionDateTime());
        transaction.setDescription(dto.getDescription());
        transaction.setReferenceNumber(dto.getReferenceNumber());
        transaction.setDebitAmount(dto.getDebitAmount());
        transaction.setCreditAmount(dto.getCreditAmount());
        
        // Set upload summary ID for proper linkage (preferred over source_file string)
        if (uploadSummary != null) {
            transaction.setUploadSummaryId(uploadSummary.getId());
            System.out.println("Linked transaction to upload summary ID: " + uploadSummary.getId());
        }
        
        transaction.setUploadedAt(LocalDateTime.now());
        
        // Set intelligent defaults for isExpense and isIncome based on transaction amounts
        boolean hasDebit = dto.getDebitAmount() != null && dto.getDebitAmount().compareTo(java.math.BigDecimal.ZERO) > 0;
        boolean hasCredit = dto.getCreditAmount() != null && dto.getCreditAmount().compareTo(java.math.BigDecimal.ZERO) > 0;
        
        if (hasCredit && !hasDebit) {
            // Pure credit transaction should be income, not expense
            transaction.setIsExpense(false);
            transaction.setIsIncome(true);
        } else if (hasDebit && !hasCredit) {
            // Pure debit transaction should be expense, not income
            transaction.setIsExpense(true);
            transaction.setIsIncome(false);
        } else if (hasDebit && hasCredit) {
            // Mixed transaction - compare amounts to determine primary type
            if (dto.getCreditAmount().compareTo(dto.getDebitAmount()) > 0) {
                transaction.setIsExpense(false);
                transaction.setIsIncome(true);
            } else {
                transaction.setIsExpense(true);
                transaction.setIsIncome(false);
            }
        } else {
            // No amounts - use defaults (expense=true, income=false)
            transaction.setIsExpense(true);
            transaction.setIsIncome(false);
        }
        
        // Attempt auto-categorization based on learned patterns
        try {
            boolean categorized = autoCategorizationService.autoCategorizeTrnsaction(transaction);
            if (categorized) {
                System.out.println("Successfully auto-categorized transaction: category=" + transaction.getCategory().getName() + ", keyword=" + transaction.getCategorizationKeyword());
            }
        } catch (Exception e) {
            System.out.println("Failed to auto-categorize transaction: " + e.getMessage());
        }
        
        return transaction;
    }
    
    public List<Transaction> getTransactionsByAccountId(Long accountId) {
        Long userId = authUtils.getCurrentUserId();
        if (userId != null) {
            return transactionRepository.findByUserIdAndAccountIdOrderByTransactionDateTimeDesc(userId, accountId);
        }
        return transactionRepository.findByAccountId(accountId);
    }
    
    public List<Transaction> getAllTransactions() {
        Long userId = authUtils.getCurrentUserId();
        if (userId != null) {
            return transactionRepository.findByUserIdOrderByTransactionDateTimeDesc(userId);
        }
        return transactionRepository.findAll();
    }
    
    public List<TransactionDTO> getAllTransactionsDTO() {
        List<Transaction> transactions = getAllTransactions();
        return transactions.stream()
                .map(this::convertToDTO)
                .toList();
    }

    // ==================== PAGINATED METHODS FOR PERFORMANCE ====================

    /**
     * Get paginated transactions for the current user.
     * This is the main method for the transactions list view with server-side pagination.
     */
    public PaginatedTransactionResponse getAllTransactionsPaginated(int page, int size) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            return buildEmptyPaginatedResponse(page, size);
        }

        Pageable pageable = PageRequest.of(page, size);
        Page<Transaction> transactionPage = transactionRepository.findByUserIdOrderByTransactionDateTimeDesc(userId, pageable);

        return buildPaginatedResponse(transactionPage);
    }

    /**
     * Get paginated transactions filtered by month and year.
     */
    public PaginatedTransactionResponse getTransactionsByPeriodPaginated(Integer month, Integer year, int page, int size) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            return buildEmptyPaginatedResponse(page, size);
        }

        Pageable pageable = PageRequest.of(page, size);
        Page<Transaction> transactionPage;

        if (month != null && year != null) {
            transactionPage = transactionRepository.findByUserIdAndTransactionDateMonthAndYear(userId, month, year, pageable);
        } else if (year != null) {
            transactionPage = transactionRepository.findByUserIdAndTransactionDateYear(userId, year, pageable);
        } else if (month != null) {
            transactionPage = transactionRepository.findByUserIdAndTransactionDateMonth(userId, month, pageable);
        } else {
            transactionPage = transactionRepository.findByUserIdOrderByTransactionDateTimeDesc(userId, pageable);
        }

        return buildPaginatedResponse(transactionPage);
    }

    /**
     * Get paginated transactions filtered by financial year.
     */
    public PaginatedTransactionResponse getTransactionsByFinancialYearPaginated(String financialYear, int page, int size) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            return buildEmptyPaginatedResponse(page, size);
        }

        // Parse financial year (format: "2024-25" or "2024-2025")
        String[] parts = financialYear.split("-");
        if (parts.length != 2) {
            System.out.println("Invalid financial year format: " + financialYear);
            return buildEmptyPaginatedResponse(page, size);
        }

        try {
            Integer startYear = Integer.parseInt(parts[0]);
            Integer endYear = Integer.parseInt(parts[1]);

            // Handle short format (e.g., "2024-25" -> "2024-2025")
            if (endYear < 100) {
                int century = (startYear / 100) * 100;
                endYear = century + endYear;
                if (endYear < startYear) {
                    endYear += 100;
                }
            }

            // Calculate date boundaries for Indian FY (April 1 to March 31)
            LocalDateTime startDate = LocalDate.of(startYear, 4, 1).atStartOfDay();
            LocalDateTime endDate = LocalDate.of(endYear, 3, 31).atTime(23, 59, 59);

            Pageable pageable = PageRequest.of(page, size);
            Page<Transaction> transactionPage = transactionRepository.findByUserIdAndFinancialYear(userId, startDate, endDate, pageable);

            return buildPaginatedResponse(transactionPage);
        } catch (NumberFormatException e) {
            System.out.println("Error parsing financial year: " + financialYear + ": " + e.getMessage());
            return buildEmptyPaginatedResponse(page, size);
        }
    }

    /**
     * Helper method to build paginated response from Page object.
     */
    private PaginatedTransactionResponse buildPaginatedResponse(Page<Transaction> transactionPage) {
        List<TransactionDTO> content = transactionPage.getContent().stream()
                .map(this::convertToDTO)
                .toList();

        return PaginatedTransactionResponse.builder()
                .content(content)
                .page(transactionPage.getNumber())
                .size(transactionPage.getSize())
                .totalElements(transactionPage.getTotalElements())
                .totalPages(transactionPage.getTotalPages())
                .first(transactionPage.isFirst())
                .last(transactionPage.isLast())
                .hasNext(transactionPage.hasNext())
                .hasPrevious(transactionPage.hasPrevious())
                .build();
    }

    /**
     * Helper method to build empty paginated response.
     */
    private PaginatedTransactionResponse buildEmptyPaginatedResponse(int page, int size) {
        return PaginatedTransactionResponse.builder()
                .content(Collections.emptyList())
                .page(page)
                .size(size)
                .totalElements(0)
                .totalPages(0)
                .first(true)
                .last(true)
                .hasNext(false)
                .hasPrevious(false)
                .build();
    }

    // ==================== END PAGINATED METHODS ====================

    public List<TransactionDTO> getCurrentMonthTransactionsDTO() {
        java.time.LocalDate now = java.time.LocalDate.now();
        int currentMonth = now.getMonthValue();
        int currentYear = now.getYear();
        
        System.out.println("Fetching transactions for current month: " + currentMonth + "/" + currentYear);
        
        return getTransactionsByPeriodDTO(currentMonth, currentYear);
    }
    
    public List<TransactionDTO> getTransactionsByPeriodDTO(Integer month, Integer year) {
        List<Transaction> transactions = getTransactionsByPeriod(month, year);
        return transactions.stream()
                .map(this::convertToDTO)
                .toList();
    }
    
    public List<TransactionDTO> getTransactionsByFinancialYearDTO(String financialYear) {
        List<Transaction> transactions = getTransactionsByFinancialYear(financialYear);
        return transactions.stream()
                .map(this::convertToDTO)
                .toList();
    }
    
    private List<Transaction> getTransactionsByFinancialYear(String financialYear) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            System.out.println("No authenticated user found");
            return new ArrayList<>();
        }
        
        // Parse financial year (format: "2024-25" or "2024-2025")
        String[] parts = financialYear.split("-");
        if (parts.length != 2) {
            System.out.println("Invalid financial year format: " + financialYear + ". Expected format: YYYY-YY or YYYY-YYYY");
            return new ArrayList<>();
        }
        
        try {
            Integer startYear = Integer.parseInt(parts[0]);
            Integer endYear = Integer.parseInt(parts[1]);
            
            // Handle short format (e.g., "2024-25" -> "2024-2025")
            if (endYear < 100) {
                // Convert 2-digit year to 4-digit year
                // For year 25, if start year is 2024, end year should be 2025
                int century = (startYear / 100) * 100;
                endYear = century + endYear;
                
                // Handle century boundary (e.g., 1999-00 should be 1999-2000)
                if (endYear < startYear) {
                    endYear += 100;
                }
            }
            
            // Calculate exact date boundaries for Indian FY (April 1 to March 31)
            LocalDateTime startDate = LocalDate.of(startYear, 4, 1).atStartOfDay();  // April 1 of start year
            LocalDateTime endDate = LocalDate.of(endYear, 3, 31).atTime(23, 59, 59);     // March 31 of end year
            
            System.out.println("🔍 [FINANCIAL YEAR DEBUG] Fetching transactions for FY: " + financialYear);
            System.out.println("🔍 [FINANCIAL YEAR DEBUG] Parsed years: " + startYear + " to " + endYear + ", userId: " + userId);
            System.out.println("🔍 [FINANCIAL YEAR DEBUG] Exact date range: " + startDate + " to " + endDate);
            System.out.println("🔍 [FINANCIAL YEAR DEBUG] Test: 2025-06-30 should be EXCLUDED (after " + endDate + ")");
            
            List<Transaction> result = transactionRepository.findByUserIdAndFinancialYear(userId, startDate, endDate);
            
            System.out.println("🔍 [FINANCIAL YEAR DEBUG] Query returned " + result.size() + " transactions");
            if (!result.isEmpty()) {
                System.out.println("🔍 [FINANCIAL YEAR DEBUG] Sample dates from results:");
                result.stream().limit(3).forEach(t -> {
                    boolean shouldBeIncluded = !t.getTransactionDateTime().isBefore(startDate) && !t.getTransactionDateTime().isAfter(endDate);
                    System.out.println("🔍 [FINANCIAL YEAR DEBUG]   - Date: " + t.getTransactionDateTime() + ", Description: " + t.getDescription() + ", ShouldBeIncluded: " + shouldBeIncluded);
                });
            }
            
            return result;
        } catch (NumberFormatException e) {
            System.out.println("Error parsing financial year: " + financialYear + ": " + e.getMessage());
            return new ArrayList<>();
        }
    }
    
    public List<TransactionDTO> getTransactionsByAccountNumberDTO(String accountNumber) {
        // First find the account by account number, then get transactions by account ID
        Optional<Account> accountOpt = accountService.findByAccountNumber(accountNumber);
        if (accountOpt.isEmpty()) {
            return new ArrayList<>(); // Return empty list if account not found
        }
        
        List<Transaction> transactions = getTransactionsByAccountId(accountOpt.get().getId());
        return transactions.stream()
                .map(this::convertToDTO)
                .toList();
    }
    
    public TransactionDTO assignCategoryToTransactionDTO(Long transactionId, Long categoryId) {
        Transaction transaction = assignCategoryToTransaction(transactionId, categoryId);
        return convertToDTO(transaction);
    }
    
    public TransactionDTO removeCategoryFromTransactionDTO(Long transactionId) {
        Transaction transaction = removeCategoryFromTransaction(transactionId);
        return convertToDTO(transaction);
    }
    
    public TransactionDTO updateExpenseStatusDTO(Long transactionId, boolean isExpense) {
        Transaction transaction = updateExpenseStatus(transactionId, isExpense);
        return convertToDTO(transaction);
    }
    
    public TransactionDTO updateIncomeStatusDTO(Long transactionId, boolean isIncome) {
        Transaction transaction = updateIncomeStatus(transactionId, isIncome);
        return convertToDTO(transaction);
    }
    
    public TransactionDTO updateTransactionRemarksDTO(Long transactionId, String remarks) {
        Transaction transaction = updateTransactionRemarks(transactionId, remarks);
        return convertToDTO(transaction);
    }
    
    public TransactionDTO createManualTransactionDTO(com.personal.personalfinance.controller.TransactionController.ManualTransactionRequest request) {
        Transaction transaction = createManualTransaction(request);
        return convertToDTO(transaction);
    }
    
    /**
     * Convert Transaction entity to TransactionDTO
     */
    private TransactionDTO convertToDTO(Transaction transaction) {
        return TransactionDTO.builder()
                .id(transaction.getId())
                .transactionHash(transaction.getTransactionHash())
                .accountId(transaction.getAccount() != null ? transaction.getAccount().getId() : null)
                .accountNumber(transaction.getAccount() != null ? transaction.getAccount().getAccountNumber() : null)
                .accountName(transaction.getAccount() != null ? transaction.getAccount().getName() : null)
                .bankName(transaction.getAccount() != null ? transaction.getAccount().getBankName() : null)
                .transactionDateTime(transaction.getTransactionDateTime())
                .description(transaction.getDescription())
                .remarks(transaction.getRemarks())
                .referenceNumber(transaction.getReferenceNumber())
                .debitAmount(transaction.getDebitAmount())
                .creditAmount(transaction.getCreditAmount())
                .uploadedAt(transaction.getUploadedAt())
                .createdAt(transaction.getCreatedAt())
                .updatedAt(transaction.getUpdatedAt())
                .isExpense(transaction.getIsExpense())
                .isIncome(transaction.getIsIncome())
                .autoCategorized(transaction.getAutoCategorized())
                .categorizationKeyword(transaction.getCategorizationKeyword())
                .categoryId(transaction.getCategory() != null ? transaction.getCategory().getId() : null)
                .categoryName(transaction.getCategory() != null ? transaction.getCategory().getName() : null)
                .categoryIcon(transaction.getCategory() != null ? transaction.getCategory().getIcon() : null)
                .categoryColor(transaction.getCategory() != null ? transaction.getCategory().getColor() : null)
                .categoryIsActive(transaction.getCategory() != null ? transaction.getCategory().getIsActive() : null)
                .transactionSource(transaction.getUploadSummaryId() != null ? "IMPORTED" : "MANUAL")
                .build();
    }
    
    public List<Transaction> getTransactionsByPeriod(Integer month, Integer year) {
        Long userId = authUtils.getCurrentUserId();
        
        if (userId != null) {
            if (month != null && year != null) {
                return transactionRepository.findByUserIdAndTransactionDateMonthAndYear(userId, month, year);
            } else if (year != null) {
                return transactionRepository.findByUserIdAndTransactionDateYear(userId, year);
            } else if (month != null) {
                return transactionRepository.findByUserIdAndTransactionDateMonth(userId, month);
            } else {
                return transactionRepository.findByUserIdOrderByTransactionDateTimeDesc(userId);
            }
        } else {
            // Fallback for non-authenticated requests
            if (month != null && year != null) {
                return transactionRepository.findByTransactionDateMonthAndYear(month, year);
            } else if (year != null) {
                return transactionRepository.findByTransactionDateYear(year);
            } else if (month != null) {
                return transactionRepository.findByTransactionDateMonth(month);
            } else {
                return transactionRepository.findAll();
            }
        }
    }
    
    @Transactional
    public Transaction assignCategoryToTransaction(Long transactionId, Long categoryId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
        
        SpendCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found with ID: " + categoryId));
        
        // Check if category is active
        if (!category.getIsActive()) {
            throw new IllegalArgumentException("Cannot assign inactive category to transaction");
        }
        
        transaction.setCategory(category);
        
        // Learn patterns from this manual categorization (only if not already auto-categorized)
        if (!Boolean.TRUE.equals(transaction.getAutoCategorized())) {
            try {
                autoCategorizationService.learnFromCategorization(transaction, category);
                System.out.println("Learned patterns from manual categorization of transaction " + transactionId);
            } catch (Exception e) {
                System.out.println("Failed to learn patterns from categorization: " + e.getMessage());
            }
        }
        
        return transactionRepository.save(transaction);
    }
    
    @Transactional
    public com.personal.personalfinance.controller.TransactionController.BulkCategoryAssignmentResult bulkAssignCategoryToTransactions(List<Long> transactionIds, Long categoryId) {
        System.out.println("==> bulkAssignCategoryToTransactions(transactionIds.size=" + transactionIds.size() + ", categoryId=" + categoryId + ") - starting");
        
        com.personal.personalfinance.controller.TransactionController.BulkCategoryAssignmentResult result = 
                new com.personal.personalfinance.controller.TransactionController.BulkCategoryAssignmentResult();
        
        // Validate category exists and is active
        SpendCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found with ID: " + categoryId));
        
        if (!category.getIsActive()) {
            throw new IllegalArgumentException("Cannot assign inactive category to transactions");
        }
        
        // Get current user ID for security validation
        Long currentUserId = authUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new IllegalArgumentException("User authentication required");
        }
        
        int successCount = 0;
        int failedCount = 0;
        List<String> errorMessages = new ArrayList<>();
        List<TransactionDTO> updatedTransactions = new ArrayList<>();
        
        for (Long transactionId : transactionIds) {
            try {
                // Find and validate transaction belongs to current user
                Transaction transaction = transactionRepository.findById(transactionId)
                        .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
                
                // Security check: ensure transaction belongs to current user
                if (transaction.getUser() == null || !currentUserId.equals(transaction.getUser().getId())) {
                    throw new IllegalArgumentException("Transaction with ID " + transactionId + " does not belong to current user");
                }
                
                // Assign category
                transaction.setCategory(category);
                
                // Learn patterns from this manual categorization (only if not already auto-categorized)
                if (!Boolean.TRUE.equals(transaction.getAutoCategorized())) {
                    try {
                        autoCategorizationService.learnFromCategorization(transaction, category);
                        System.out.println("Learned patterns from bulk categorization of transaction " + transactionId);
                    } catch (Exception e) {
                        System.out.println("Failed to learn patterns from bulk categorization: " + e.getMessage());
                    }
                }
                
                Transaction savedTransaction = transactionRepository.save(transaction);
                
                // Convert to DTO and add to results
                TransactionDTO dto = convertToDTO(savedTransaction);
                updatedTransactions.add(dto);
                
                successCount++;
                System.out.println("Successfully assigned category " + categoryId + " to transaction " + transactionId);
                
            } catch (Exception e) {
                failedCount++;
                String errorMsg = "Failed to assign category to transaction " + transactionId + ": " + e.getMessage();
                errorMessages.add(errorMsg);
                System.out.println("Error assigning category " + categoryId + " to transaction " + transactionId + ": " + e.getMessage());
            }
        }
        
        result.setSuccessCount(successCount);
        result.setFailedCount(failedCount);
        result.setErrorMessages(errorMessages);
        result.setUpdatedTransactions(updatedTransactions);
        
        System.out.println("<== bulkAssignCategoryToTransactions() - completed: " + successCount + " successful, " + failedCount + " failed");
        
        return result;
    }
    
    @Transactional
    public Transaction removeCategoryFromTransaction(Long transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
        
        transaction.setCategory(null);
        return transactionRepository.save(transaction);
    }
    
    @Transactional
    public Transaction updateExpenseStatus(Long transactionId, boolean isExpense) {
        System.out.println("==> updateExpenseStatus(transactionId=" + transactionId + ", isExpense=" + isExpense + ") - starting");

        // Get current user ID for authorization check
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User not authenticated");
        }

        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));

        // Security check: ensure transaction belongs to current user
        if (transaction.getUser() == null || !userId.equals(transaction.getUser().getId())) {
            throw new IllegalArgumentException("Transaction does not belong to current user");
        }

        transaction.setIsExpense(isExpense);
        Transaction savedTransaction = transactionRepository.save(transaction);

        System.out.println("<== updateExpenseStatus() - completed successfully for transaction ID: " + transactionId);
        return savedTransaction;
    }
    
    @Transactional
    public Transaction updateIncomeStatus(Long transactionId, boolean isIncome) {
        System.out.println("==> updateIncomeStatus(transactionId=" + transactionId + ", isIncome=" + isIncome + ") - starting");

        // Get current user ID for authorization check
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User not authenticated");
        }

        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));

        // Security check: ensure transaction belongs to current user
        if (transaction.getUser() == null || !userId.equals(transaction.getUser().getId())) {
            throw new IllegalArgumentException("Transaction does not belong to current user");
        }

        transaction.setIsIncome(isIncome);
        Transaction savedTransaction = transactionRepository.save(transaction);

        System.out.println("<== updateIncomeStatus() - completed successfully for transaction ID: " + transactionId);

        return savedTransaction;
    }
    
    
    @Transactional
    public Transaction createManualTransaction(com.personal.personalfinance.controller.TransactionController.ManualTransactionRequest request) {
        System.out.println("Creating manual transaction with amount: " + request.getAmount() + ", type: " + request.getType());
        
        // Get or create default account if not specified
        Account account = null;
        if (request.getAccountId() != null) {
            account = accountService.getAccountById(request.getAccountId())
                    .orElseThrow(() -> new IllegalArgumentException("Account not found with ID: " + request.getAccountId()));
        } else {
            // Use default cash account (should always exist for users)
            account = accountService.getCashAccount();
        }
        
        // Create transaction entity
        Transaction transaction = new Transaction();
        
        // Generate transaction hash
        String descriptionForHash = request.getRemarks() != null ? request.getRemarks() : 
                                   (request.getDescription() != null ? request.getDescription() : "Manual Transaction");
        String dataToHash = String.format("MANUAL|%s|%s|%s|%s",
                account.getAccountNumber(),
                request.getDate().toString(),
                request.getAmount().toString(),
                descriptionForHash
        );
        transaction.setTransactionHash(DigestUtils.sha256Hex(dataToHash));
        
        // Set account information and link entities
        transaction.setAccount(account);

        transaction.setUser(account.getUser());
        
        // Set transaction details
        transaction.setTransactionDateTime(request.getDate().atStartOfDay());
        transaction.setDescription(request.getDescription() != null ? request.getDescription() : "Manual Cash Transaction");
        transaction.setRemarks(request.getRemarks()); // Set remarks from the request
        transaction.setReferenceNumber("MANUAL-" + System.currentTimeMillis());
        
        // Set amounts based on type
        boolean isIncome = request.getType().equalsIgnoreCase("income");
        if (isIncome) {
            transaction.setCreditAmount(request.getAmount());
            transaction.setDebitAmount(null);
        } else {
            transaction.setDebitAmount(request.getAmount());
            transaction.setCreditAmount(null);
        }

        // Set isExpense and isIncome flags from request if provided, otherwise use defaults
        if (request.getIsExpense() != null) {
            transaction.setIsExpense(request.getIsExpense());
        } else {
            transaction.setIsExpense(!isIncome); // Default: expense if not income
        }

        if (request.getIsIncome() != null) {
            transaction.setIsIncome(request.getIsIncome());
        } else {
            transaction.setIsIncome(isIncome); // Default: income if type is income
        }
        
        transaction.setUploadedAt(java.time.LocalDateTime.now());
        
        // Set category if provided
        if (request.getCategoryId() != null) {
            Optional<SpendCategory> category = categoryRepository.findById(request.getCategoryId());
            if (category.isPresent() && category.get().getUser().equals(account.getUser())) {
                transaction.setCategory(category.get());
                System.out.println("Assigned category '" + category.get().getName() + "' to manual transaction");
            } else {
                System.out.println("Category with ID " + request.getCategoryId() + " not found or not accessible for user");
            }
        }
        
        // Save transaction
        Transaction savedTransaction = transactionRepository.save(transaction);
        
        System.out.println("Successfully created manual transaction with ID: " + savedTransaction.getId());
        return savedTransaction;
    }
    
    @Transactional
    public Transaction updateTransactionRemarks(Long transactionId, String remarks) {
        System.out.println("Updating remarks for transaction ID: " + transactionId + " to: " + remarks);
        
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
        
        transaction.setRemarks(remarks != null ? remarks : "");
        
        Transaction savedTransaction = transactionRepository.save(transaction);
        
        System.out.println("Successfully updated remarks for transaction ID: " + transactionId);
        return savedTransaction;
    }
    
    public List<Transaction> searchTransactionsByUser(String description, BigDecimal minAmount, BigDecimal maxAmount, Integer month, Integer year) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            System.out.println("No authenticated user found for search");
            return Collections.emptyList();
        }
        
        System.out.println("Searching transactions for user " + userId + ": description='" + description + "', minAmount=" + minAmount + ", maxAmount=" + maxAmount + ", month=" + month + ", year=" + year);
        
        // Build search criteria
        boolean hasDescription = description != null && !description.trim().isEmpty();
        boolean hasAmountFilter = minAmount != null && maxAmount != null;
        boolean hasDateFilter = month != null && year != null;
        
        List<Transaction> results;
        
        if (hasDescription && hasAmountFilter && hasDateFilter) {
            // All filters
            results = transactionRepository.findByUserIdAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(
                    userId, description.trim(), minAmount, maxAmount, month, year);
        } else if (hasDescription && hasAmountFilter) {
            // Description + Amount
            results = transactionRepository.findByUserIdAndDescriptionContainingIgnoreCaseAndAmountBetween(
                    userId, description.trim(), minAmount, maxAmount);
        } else if (hasDescription && hasDateFilter) {
            // Description + Date
            results = transactionRepository.findByUserIdAndDescriptionContainingIgnoreCaseAndTransactionDateMonthAndYear(
                    userId, description.trim(), month, year);
        } else if (hasAmountFilter && hasDateFilter) {
            // Amount + Date
            results = transactionRepository.findByUserIdAndAmountBetweenAndTransactionDateMonthAndYear(
                    userId, minAmount, maxAmount, month, year);
        } else if (hasDescription) {
            // Description only
            results = transactionRepository.findByUserIdAndDescriptionContainingIgnoreCase(userId, description.trim());
        } else if (hasAmountFilter) {
            // Amount only
            results = transactionRepository.findByUserIdAndAmountBetween(userId, minAmount, maxAmount);
        } else {
            // No search criteria - return user's transactions with optional date filter
            if (hasDateFilter) {
                results = transactionRepository.findByUserIdAndTransactionDateMonthAndYear(userId, month, year);
            } else {
                results = transactionRepository.findByUserIdOrderByTransactionDateTimeDesc(userId);
            }
        }
        
        System.out.println("Search returned " + results.size() + " transactions for user " + userId);
        return results;
    }
    
    public List<TransactionDTO> searchTransactionsByUserDTO(String description, BigDecimal minAmount, BigDecimal maxAmount, Integer month, Integer year) {
        List<Transaction> transactions = searchTransactionsByUser(description, minAmount, maxAmount, month, year);
        return transactions.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    // Overloaded method with category filtering
    public List<TransactionDTO> searchTransactionsByUserDTO(String description, BigDecimal minAmount, BigDecimal maxAmount, Integer month, Integer year, Long categoryId, Boolean includeUncategorized) {
        List<Transaction> transactions = searchTransactionsByUser(description, minAmount, maxAmount, month, year, categoryId, includeUncategorized);
        return transactions.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    // New search method with category filtering
    public List<Transaction> searchTransactionsByUser(String description, BigDecimal minAmount, BigDecimal maxAmount, Integer month, Integer year, Long categoryId, Boolean includeUncategorized) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            System.out.println("No authenticated user found for search");
            return Collections.emptyList();
        }
        
        System.out.println("Searching transactions for user " + userId + ": description='" + description + "', minAmount=" + minAmount + ", maxAmount=" + maxAmount + ", month=" + month + ", year=" + year + ", categoryId=" + categoryId + ", includeUncategorized=" + includeUncategorized);
        
        // Build search criteria
        boolean hasDescription = description != null && !description.trim().isEmpty();
        boolean hasAmountFilter = minAmount != null && maxAmount != null;
        boolean hasDateFilter = month != null && year != null;
        boolean hasCategoryFilter = categoryId != null;
        boolean showUncategorized = Boolean.TRUE.equals(includeUncategorized);
        
        // If both categoryId and includeUncategorized are specified, prioritize categoryId
        if (hasCategoryFilter && showUncategorized) {
            System.out.println("Both categoryId (" + categoryId + ") and includeUncategorized (true) specified, using categoryId");
            showUncategorized = false;
        }
        
        List<Transaction> results;
        
        // Handle category-specific searches
        if (hasCategoryFilter || showUncategorized) {
            if (hasDescription && hasAmountFilter && hasDateFilter) {
                // All filters with category
                if (hasCategoryFilter) {
                    results = transactionRepository.findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(
                            userId, categoryId, description.trim(), minAmount, maxAmount, month, year);
                } else {
                    results = transactionRepository.findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(
                            userId, description.trim(), minAmount, maxAmount, month, year);
                }
            } else if (hasDescription && hasAmountFilter) {
                // Description + Amount with category
                if (hasCategoryFilter) {
                    results = transactionRepository.findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCaseAndAmountBetween(
                            userId, categoryId, description.trim(), minAmount, maxAmount);
                } else {
                    results = transactionRepository.findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCaseAndAmountBetween(
                            userId, description.trim(), minAmount, maxAmount);
                }
            } else if (hasDescription && hasDateFilter) {
                // Description + Date with category - need to filter manually for date since no direct method
                if (hasCategoryFilter) {
                    results = transactionRepository.findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCase(
                            userId, categoryId, description.trim());
                } else {
                    results = transactionRepository.findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCase(
                            userId, description.trim());
                }
                // Filter by date manually
                results = results.stream()
                        .filter(t -> {
                            java.time.LocalDate date = t.getTransactionDateTime().toLocalDate();
                            return date.getMonthValue() == month && date.getYear() == year;
                        })
                        .collect(Collectors.toList());
            } else if (hasAmountFilter && hasDateFilter) {
                // Amount + Date with category - need to filter manually for date
                if (hasCategoryFilter) {
                    results = transactionRepository.findByUserIdAndCategoryIdAndAmountBetween(
                            userId, categoryId, minAmount, maxAmount);
                } else {
                    results = transactionRepository.findByUserIdAndCategoryIsNullAndAmountBetween(
                            userId, minAmount, maxAmount);
                }
                // Filter by date manually
                results = results.stream()
                        .filter(t -> {
                            java.time.LocalDate date = t.getTransactionDateTime().toLocalDate();
                            return date.getMonthValue() == month && date.getYear() == year;
                        })
                        .collect(Collectors.toList());
            } else if (hasDescription) {
                // Description only with category
                if (hasCategoryFilter) {
                    results = transactionRepository.findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCase(
                            userId, categoryId, description.trim());
                } else {
                    results = transactionRepository.findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCase(
                            userId, description.trim());
                }
            } else if (hasAmountFilter) {
                // Amount only with category
                if (hasCategoryFilter) {
                    results = transactionRepository.findByUserIdAndCategoryIdAndAmountBetween(
                            userId, categoryId, minAmount, maxAmount);
                } else {
                    results = transactionRepository.findByUserIdAndCategoryIsNullAndAmountBetween(
                            userId, minAmount, maxAmount);
                }
            } else {
                // Category filter only with optional date filter
                if (hasDateFilter) {
                    if (hasCategoryFilter) {
                        results = transactionRepository.findByUserIdAndCategoryIdAndTransactionDateMonthAndYear(
                                userId, categoryId, month, year);
                    } else {
                        results = transactionRepository.findByUserIdAndCategoryIsNullAndTransactionDateMonthAndYear(
                                userId, month, year);
                    }
                } else {
                    if (hasCategoryFilter) {
                        results = transactionRepository.findByUserIdAndCategoryId(userId, categoryId);
                    } else {
                        results = transactionRepository.findByUserIdAndCategoryIsNull(userId);
                    }
                }
            }
        } else {
            // Fall back to original search without category filtering
            results = searchTransactionsByUser(description, minAmount, maxAmount, month, year);
        }
        
        System.out.println("Category-filtered search returned " + results.size() + " transactions for user " + userId);
        return results;
    }

    @Transactional
    private ExcelUploadSummary saveUploadSummary(List<TransactionDTO> parsedTransactions, String fileName, 
                                  int importedRecords, int duplicateRecords, int errorRecords) {
        System.out.println("Calculating upload summary for file: " + fileName);
        
        // Calculate totals from parsed transactions
        BigDecimal totalDeposits = BigDecimal.ZERO;
        BigDecimal totalWithdrawals = BigDecimal.ZERO;
        
        for (TransactionDTO dto : parsedTransactions) {
            if (dto.getCreditAmount() != null && dto.getCreditAmount().compareTo(BigDecimal.ZERO) > 0) {
                totalDeposits = totalDeposits.add(dto.getCreditAmount());
            }
            if (dto.getDebitAmount() != null && dto.getDebitAmount().compareTo(BigDecimal.ZERO) > 0) {
                totalWithdrawals = totalWithdrawals.add(dto.getDebitAmount());
            }
        }
        
        // Get current user ID
        Long userId = authUtils.getCurrentUserId();
        
        // Create and save upload summary
        ExcelUploadSummary summary = ExcelUploadSummary.builder()
                .fileName(fileName)
                .totalDeposits(totalDeposits)
                .totalWithdrawals(totalWithdrawals)
                .transactionCount(parsedTransactions.size())
                .importedRecords(importedRecords)
                .duplicateRecords(duplicateRecords)
                .errorRecords(errorRecords)
                .userId(userId)
                .uploadedAt(LocalDateTime.now())
                .build();
        
        ExcelUploadSummary savedSummary = excelUploadSummaryRepository.save(summary);
        
        System.out.println("Saved upload summary - ID: " + savedSummary.getId() + ", File: " + fileName + ", Deposits: " + totalDeposits + ", Withdrawals: " + totalWithdrawals + ", Transactions: " + parsedTransactions.size());
        
        return savedSummary;
    }
    
    /**
     * Check if a transaction is a manually created transaction
     */
    public boolean isManualTransaction(Transaction transaction) {
        return transaction.getUploadSummaryId() == null || 
               (transaction.getAccount() != null && "MANUAL".equals(transaction.getAccount().getBankName())) ||
               (transaction.getReferenceNumber() != null && transaction.getReferenceNumber().startsWith("MANUAL-"));
    }
    
    /**
     * Delete a manual transaction
     */
    @Transactional
    public void deleteManualTransaction(Long transactionId) {
        System.out.println("Attempting to delete transaction with ID: " + transactionId);
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User not authenticated");
        }
        
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
        
        // Check if user owns this transaction
        if (!userId.equals(transaction.getUser().getId())) {
            throw new IllegalArgumentException("User does not have permission to delete this transaction");
        }
        
        // Check if it's a manual transaction
        if (!isManualTransaction(transaction)) {
            throw new IllegalArgumentException("Only manual transactions can be deleted. This transaction was imported from a bank statement.");
        }
        
        transactionRepository.delete(transaction);
        System.out.println("Successfully deleted manual transaction with ID: " + transactionId);
    }
    
    /**
     * Bulk delete multiple manual transactions
     */
    @Transactional
    public BulkDeleteResult bulkDeleteTransactions(List<Long> transactionIds) {
        System.out.println("Starting bulk delete for " + transactionIds.size() + " transactions");
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User not authenticated");
        }
        
        List<String> errorMessages = new ArrayList<>();
        List<Long> deletedTransactionIds = new ArrayList<>();
        int successCount = 0;
        int failedCount = 0;
        
        for (Long transactionId : transactionIds) {
            try {
                Transaction transaction = transactionRepository.findById(transactionId)
                        .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
                
                // Check if user owns this transaction
                if (!userId.equals(transaction.getUser().getId())) {
                    errorMessages.add("Transaction ID " + transactionId + ": User does not have permission to delete this transaction");
                    failedCount++;
                    continue;
                }
                
                // Check if it's a manual transaction
                if (!isManualTransaction(transaction)) {
                    errorMessages.add("Transaction ID " + transactionId + ": Only manual transactions can be deleted. This transaction was imported from a bank statement.");
                    failedCount++;
                    continue;
                }
                
                transactionRepository.delete(transaction);
                deletedTransactionIds.add(transactionId);
                successCount++;
                System.out.println("Successfully deleted transaction with ID: " + transactionId);
                
            } catch (Exception e) {
                System.out.println("Error deleting transaction " + transactionId + ": " + e.getMessage());
                errorMessages.add("Transaction ID " + transactionId + ": " + e.getMessage());
                failedCount++;
            }
        }
        
        System.out.println("Bulk delete completed: " + successCount + " successful, " + failedCount + " failed");
        
        return new BulkDeleteResult(successCount, failedCount, errorMessages, deletedTransactionIds);
    }
    
    /**
     * Update a manual transaction with new details
     */
    @Transactional
    public Transaction updateManualTransaction(Long transactionId, com.personal.personalfinance.controller.TransactionController.ManualTransactionRequest request) {
        System.out.println("Updating manual transaction with ID: " + transactionId);
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User not authenticated");
        }
        
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
        
        // Check if user owns this transaction
        if (!userId.equals(transaction.getUser().getId())) {
            throw new IllegalArgumentException("User does not have permission to edit this transaction");
        }
        
        // Check if it's a manual transaction
        if (!isManualTransaction(transaction)) {
            throw new IllegalArgumentException("Only manual transactions can be edited. This transaction was imported from a bank statement.");
        }
        
        // Validate request
        if (request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount is required and must be greater than 0");
        }
        
        if (request.getType() == null || (!request.getType().equalsIgnoreCase("income") && !request.getType().equalsIgnoreCase("expense"))) {
            throw new IllegalArgumentException("Type must be either 'income' or 'expense'");
        }
        
        if (request.getDate() == null) {
            throw new IllegalArgumentException("Date is required");
        }
        
        // Get account if specified, or keep existing account
        Account account = transaction.getAccount();
        if (request.getAccountId() != null && !request.getAccountId().equals(account.getId())) {
            account = accountService.getAccountById(request.getAccountId())
                    .orElseThrow(() -> new IllegalArgumentException("Account not found with ID: " + request.getAccountId()));
            
            // Ensure account belongs to the user
            if (!userId.equals(account.getUser().getId())) {
                throw new IllegalArgumentException("Account does not belong to the user");
            }
        }
        
        // Generate new transaction hash with updated data
        String descriptionForHash = request.getRemarks() != null ? request.getRemarks() : 
                                   (request.getDescription() != null ? request.getDescription() : "Manual Transaction");
        String dataToHash = String.format("MANUAL|%s|%s|%s|%s",
                account.getAccountNumber(),
                request.getDate().toString(),
                request.getAmount().toString(),
                descriptionForHash
        );
        transaction.setTransactionHash(DigestUtils.sha256Hex(dataToHash));
        
        // Update account information if changed
        if (!account.getId().equals(transaction.getAccount().getId())) {
            transaction.setAccount(account);
        }
        
        // Update transaction details
        transaction.setTransactionDateTime(request.getDate().atStartOfDay());
        transaction.setDescription(request.getDescription() != null ? request.getDescription() : "Manual Cash Transaction");
        transaction.setRemarks(request.getRemarks());
        
        // Update amounts based on type
        boolean isIncome = request.getType().equalsIgnoreCase("income");
        if (isIncome) {
            transaction.setCreditAmount(request.getAmount());
            transaction.setDebitAmount(null);
            transaction.setIsIncome(true);
            transaction.setIsExpense(false);
        } else {
            transaction.setDebitAmount(request.getAmount());
            transaction.setCreditAmount(null);
            transaction.setIsIncome(false);
            transaction.setIsExpense(true);
        }
        
        Transaction savedTransaction = transactionRepository.save(transaction);
        System.out.println("Successfully updated manual transaction with ID: " + savedTransaction.getId());
        
        return savedTransaction;
    }
    
    /**
     * Update a manual transaction and return DTO
     */
    @Transactional
    public TransactionDTO updateManualTransactionDTO(Long transactionId, com.personal.personalfinance.controller.TransactionController.ManualTransactionRequest request) {
        Transaction transaction = updateManualTransaction(transactionId, request);
        return convertToDTO(transaction);
    }
    
    /**
     * Update a transaction comprehensively (category, remarks, expense/income flags, and manual fields)
     */
    @Transactional
    public TransactionDTO updateTransactionComprehensiveDTO(Long transactionId, com.personal.personalfinance.controller.TransactionController.ComprehensiveUpdateRequest request) {
        System.out.println("Updating transaction comprehensively with ID: " + transactionId);
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User not authenticated");
        }
        
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + transactionId));
        
        // Ensure the transaction belongs to the current user
        if (transaction.getAccount() != null && !transaction.getAccount().getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("Transaction does not belong to the current user");
        }
        
        // Update category if provided
        if (request.getCategoryId() != null) {
            SpendCategory category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new IllegalArgumentException("Category not found with ID: " + request.getCategoryId()));
            
            // Ensure the category belongs to the current user
            if (!category.getUser().getId().equals(userId)) {
                throw new IllegalArgumentException("Category does not belong to the current user");
            }
            
            transaction.setCategory(category);
        } else if (request.getCategoryId() == null && transaction.getCategory() != null) {
            // Remove category if explicitly set to null
            transaction.setCategory(null);
        }
        
        // Update remarks
        transaction.setRemarks(request.getRemarks());
        
        // Update expense/income flags
        if (request.getIsExpense() != null) {
            transaction.setIsExpense(request.getIsExpense());
        }
        if (request.getIsIncome() != null) {
            transaction.setIsIncome(request.getIsIncome());
        }
        
        // Determine if this is a manual transaction for special handling
        boolean isManualTransaction = transaction.getUploadSummaryId() == null || 
                                     (transaction.getAccount() != null && "MANUAL".equals(transaction.getAccount().getBankName())) ||
                                     (transaction.getReferenceNumber() != null && transaction.getReferenceNumber().startsWith("MANUAL-"));
        
        System.out.println("🔍 [TRANSACTION TYPE DEBUG] Transaction ID: " + transactionId + 
            ", isManualTransaction: " + isManualTransaction + 
            ", uploadSummaryId: " + transaction.getUploadSummaryId() + 
            ", bankName: " + (transaction.getAccount() != null ? transaction.getAccount().getBankName() : "null") +
            ", refNumber: " + transaction.getReferenceNumber());
        
        // Update amount for ALL transactions (not just manual ones)
        if (request.getAmount() != null) {
            if (request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Amount must be greater than 0");
            }
            
            // Set the amount based on transaction type
            String type = request.getType() != null ? request.getType() : "expense";
            if ("income".equals(type)) {
                transaction.setCreditAmount(request.getAmount());
                transaction.setDebitAmount(null);
                System.out.println("🔍 [AMOUNT UPDATE] Set credit amount: " + request.getAmount() + " for transaction " + transactionId);
            } else {
                transaction.setDebitAmount(request.getAmount());
                transaction.setCreditAmount(null);
                System.out.println("🔍 [AMOUNT UPDATE] Set debit amount: " + request.getAmount() + " for transaction " + transactionId);
            }
        }
        
        // Update date for ALL transactions (not just manual ones)
        if (request.getDate() != null) {
            transaction.setTransactionDateTime(request.getDate().atStartOfDay());
            System.out.println("🔍 [DATE UPDATE] Set transaction date: " + request.getDate() + " for transaction " + transactionId);
        }
        
        // Update description for ALL transactions (not just manual ones)
        if (request.getDescription() != null) {
            transaction.setDescription(request.getDescription());
            System.out.println("🔍 [DESCRIPTION UPDATE] Set description: " + request.getDescription() + " for transaction " + transactionId);
        }
        
        // Account updates are only for manual transactions (imported transactions keep their original account)
        if (isManualTransaction) {
            // Update account if provided
            if (request.getAccountId() != null) {
                System.out.println("🔍 [ACCOUNT DEBUG] Comprehensive update requesting account ID: " + request.getAccountId() + " for user: " + userId);
                
                Optional<Account> accountOpt = accountService.getAccountById(request.getAccountId());
                if (accountOpt.isEmpty()) {
                    System.out.println("❌ [ACCOUNT DEBUG] Account not found or not accessible: ID=" + request.getAccountId() + ", userId=" + userId);
                    throw new IllegalArgumentException("Account not found or not accessible with ID: " + request.getAccountId() + ". Please select a valid account from your account list.");
                }
                
                Account account = accountOpt.get();
                if (!account.getUser().getId().equals(userId)) {
                    System.out.println("❌ [ACCOUNT DEBUG] Account ownership mismatch: accountId=" + request.getAccountId() + ", accountOwner=" + account.getUser().getId() + ", currentUser=" + userId);
                    throw new IllegalArgumentException("Account with ID " + request.getAccountId() + " does not belong to the current user");
                }
                
                System.out.println("✅ [ACCOUNT DEBUG] Account validation successful: " + account.getName() + " (" + account.getBankName() + ")");
                transaction.setAccount(account);
            } else if (request.getAccountId() == null) {
                // Set to null for cash transactions
                System.out.println("🔍 [ACCOUNT DEBUG] Setting account to null for cash transaction");
                transaction.setAccount(null);
            }
        }
        
        // Recalculate hash for duplicate detection (for all transactions)
        if (request.getAmount() != null || request.getDate() != null || request.getDescription() != null || 
            (isManualTransaction && request.getAccountId() != null)) {
            String newHash = DigestUtils.sha256Hex(
                String.format("%s|%s|%s|%s",
                    transaction.getAccount() != null ? transaction.getAccount().getAccountNumber() : "",
                    transaction.getTransactionDateTime(),
                    transaction.getDebitAmount() != null ? transaction.getDebitAmount() : transaction.getCreditAmount(),
                    transaction.getDescription()
                )
            );
            transaction.setTransactionHash(newHash);
            System.out.println("🔍 [HASH UPDATE] Recalculated transaction hash for transaction " + transactionId);
        }
        
        transaction.setUpdatedAt(LocalDateTime.now());
        
        Transaction savedTransaction = transactionRepository.save(transaction);
        System.out.println("Successfully updated transaction comprehensively with ID: " + savedTransaction.getId());
        
        return convertToDTO(savedTransaction);
    }
    
    @Transactional
    private void updateUploadSummary(Long uploadSummaryId, int importedCount, int duplicateCount, int failedCount) {
        try {
            ExcelUploadSummary uploadSummary = excelUploadSummaryRepository.findById(uploadSummaryId)
                .orElse(null);
            
            if (uploadSummary != null) {
                uploadSummary.setImportedRecords(importedCount);
                uploadSummary.setDuplicateRecords(duplicateCount);
                uploadSummary.setErrorRecords(failedCount);
                excelUploadSummaryRepository.save(uploadSummary);
                System.out.println("Updated upload summary " + uploadSummaryId + " with final counts");
            }
        } catch (Exception e) {
            System.out.println("Failed to update upload summary " + uploadSummaryId + ": " + e.getMessage());
        }
    }
    
    @Transactional
    public ImportResultDTO importTransactionsWithMapping(MultipartFile file, Long accountId, ColumnMappingDTO columnMapping) {
        String fileName = file.getOriginalFilename();
        System.out.println("Starting import: file=" + fileName + ", account=" + accountId + ", template=" + columnMapping.getTemplateName());

        List<String> errors = new ArrayList<>();
        ImportResultDTO.ImportResultDTOBuilder resultBuilder = ImportResultDTO.builder()
                .fileName(fileName)
                .importedAt(LocalDateTime.now());

        try {
            // Step 1: Save template IMMEDIATELY if user requested it (no complex callbacks)
            handleImmediateTemplateSaving(columnMapping, accountId);
            
            // Step 2: Validate account and parse transactions
            Account account = accountService.getAccountById(accountId)
                    .orElseThrow(() -> new IllegalArgumentException("Account not found with ID: " + accountId));

            List<TransactionDTO> parsedTransactions = universalExcelParserService.parseWithMapping(
                    file, columnMapping, account.getAccountNumber(), account.getBankName());

            if (parsedTransactions.isEmpty()) {
                return buildEmptyResult(resultBuilder, errors);
            }

            // Step 3: Setup result builder with account info
            resultBuilder.accountNumber(account.getAccountNumber())
                        .bankName(account.getBankName() != null ? account.getBankName() : "UNIVERSAL")
                        .totalRecords(parsedTransactions.size());

            // Step 4: Process transactions and handle duplicates WITH DEBUG LOGGING
            ProcessingResult result = processTransactionsForImportWithDebug(parsedTransactions, account, fileName, errors);

            // Step 5: Build and return result
            String message = buildImportMessage(result.importedCount, result.duplicateCount, columnMapping.getTemplateName());

            System.out.println("Import completed: " + result.importedCount + " imported, " + result.duplicateCount + " duplicates, " + result.failedCount + " failed");

            return resultBuilder
                    .importedRecords(result.importedCount)
                    .duplicateRecords(result.duplicateCount)
                    .failedRecords(result.failedCount)
                    .message(message)
                    .errors(errors)
                    .build();

        } catch (IOException e) {
            System.out.println("IO error processing file " + fileName + ": " + e.getMessage());
            return buildErrorResult(resultBuilder, "Error reading file: " + e.getMessage(), errors);
        } catch (Exception e) {
            System.out.println("Unexpected error processing file " + fileName + ": " + e.getMessage());
            return buildErrorResult(resultBuilder, "Unexpected error: " + e.getMessage(), errors);
        }
    }
    
    // Helper methods for optimized import
    
    private void handleImmediateTemplateSaving(ColumnMappingDTO columnMapping, Long accountId) {
        boolean userRequestedSave = columnMapping.getSaveAsTemplate() != null && columnMapping.getSaveAsTemplate();
        if (!userRequestedSave) return;
        
        try {
            saveColumnMappingInNewTransaction(columnMapping, 0, 0);
            System.out.println("✅ Template saved: " + columnMapping.getTemplateName());
        } catch (Exception e) {
            System.out.println("Failed to save template: " + e.getMessage());
        }
    }
    
    private ProcessingResult processTransactionsForImportWithDebug(List<TransactionDTO> parsedTransactions, 
                                                          Account account, String fileName, List<String> errors) {
        Map<String, TransactionDTO> uniqueTransactions = new LinkedHashMap<>();
        for (TransactionDTO dto : parsedTransactions) {
            String hash = generateTransactionHashWithDebug(dto, account);
            uniqueTransactions.put(hash, dto);
        }

        Set<String> existingHashes = transactionRepository.findExistingTransactionHashes(uniqueTransactions.keySet());
        System.out.println("🔍 DEBUG: Found " + existingHashes.size() + " duplicates out of " + uniqueTransactions.size() + " unique transactions");
        
        ExcelUploadSummary uploadSummary = null;
        try {
            uploadSummary = saveUploadSummary(parsedTransactions, fileName, uniqueTransactions.size() - existingHashes.size(), existingHashes.size(), 0);
        } catch (Exception e) {
            System.out.println("Failed to create upload summary: " + e.getMessage());
        }

        List<Transaction> transactionsToSave = new ArrayList<>();
        int duplicateCount = 0, failedCount = 0;

        for (Map.Entry<String, TransactionDTO> entry : uniqueTransactions.entrySet()) {
            if (existingHashes.contains(entry.getKey())) {
                duplicateCount++;
                continue;
            }
            try {
                Transaction transaction = convertToEntity(entry.getValue(), entry.getKey(), account, uploadSummary);
                if (autoCategorizationService != null) {
                    autoCategorizationService.autoCategorizeTrnsaction(transaction);
                }
                transactionsToSave.add(transaction);
                if (transactionsToSave.size() >= BATCH_SIZE) {
                    transactionRepository.saveAll(transactionsToSave);
                    transactionsToSave.clear();
                }
            } catch (Exception e) {
                failedCount++;
                errors.add("Failed: " + entry.getValue().getDescription());
                System.out.println("Failed to process: " + e.getMessage());
            }
        }

        if (!transactionsToSave.isEmpty()) {
            transactionRepository.saveAll(transactionsToSave);
        }

        int importedCount = uniqueTransactions.size() - existingHashes.size() - failedCount;
        if (uploadSummary != null) {
            try {
                updateUploadSummary(uploadSummary.getId(), importedCount, duplicateCount, failedCount);
            } catch (Exception e) {
            System.out.println("Failed to update summary: " + e.getMessage());
            }
        }

        return new ProcessingResult(importedCount, duplicateCount, failedCount);
    }
    
    private String generateTransactionHashWithDebug(TransactionDTO dto, Account account) {
        String accountNumber = account.getAccountNumber() != null ? account.getAccountNumber() : "";
        String transactionDate = dto.getTransactionDateTime() != null ? dto.getTransactionDateTime().toLocalDate().toString() : "";
        String debitAmount = dto.getDebitAmount() != null ? dto.getDebitAmount().toString() : "0";
        String creditAmount = dto.getCreditAmount() != null ? dto.getCreditAmount().toString() : "0";
        String description = dto.getDescription() != null ? dto.getDescription() : "";
        
        String dataToHash = String.format("%s|%s|%s|%s|%s", accountNumber, transactionDate, debitAmount, creditAmount, description);
        String hash = DigestUtils.sha256Hex(dataToHash);
        
        if (duplicateDebugCount < 3) {
            System.out.println("🔍 HASH DEBUG #" + (duplicateDebugCount + 1) + ": " + dataToHash);
            System.out.println("🔍 HASH -> " + hash);
            duplicateDebugCount++;
        }
        
        return hash;
    }
    
    private int duplicateDebugCount = 0;
    
    private String buildImportMessage(int importedCount, int duplicateCount, String templateName) {
        if (importedCount > 0) {
            return String.format("Imported %d transactions using %s", importedCount, templateName);
        } else if (duplicateCount > 0) {
            return "All transactions are duplicates";
        } else {
            return "No transactions processed";
        }
    }

    private ImportResultDTO buildEmptyResult(ImportResultDTO.ImportResultDTOBuilder resultBuilder, List<String> errors) {
        return resultBuilder.totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0)
                .message("No transactions found").errors(errors).build();
    }

    private ImportResultDTO buildErrorResult(ImportResultDTO.ImportResultDTOBuilder resultBuilder, String message, List<String> errors) {
        return resultBuilder.totalRecords(0).importedRecords(0).duplicateRecords(0).failedRecords(0)
                .message(message).errors(errors).build();
    }

    private static class ProcessingResult {
        final int importedCount, duplicateCount, failedCount;
        ProcessingResult(int importedCount, int duplicateCount, int failedCount) {
            this.importedCount = importedCount;
            this.duplicateCount = duplicateCount;
            this.failedCount = failedCount;
        }
    }
    
    
    /**
     * Save column mapping in a new transaction to avoid rollback issues
     * This method runs in a separate transaction using REQUIRES_NEW propagation
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void saveColumnMappingInNewTransaction(ColumnMappingDTO columnMapping, int importedCount, int duplicateCount) {
        try {
            ColumnMappingDTO savedTemplate = columnMappingService.createColumnMapping(columnMapping);
            System.out.println("✅ SUCCESS User-requested column mapping template saved in NEW TRANSACTION: " + columnMapping.getTemplateName() + " with ID: " + savedTemplate.getId() + " after import with " + importedCount + " imported, " + duplicateCount + " duplicates");
        } catch (Exception e) {
            System.out.println("❌ FAILED to save column mapping template '" + columnMapping.getTemplateName() + "' in new transaction: " + e.getMessage());
            e.printStackTrace();
            throw e; // Re-throw to let caller handle
        }
    }

    @Transactional
    public ImportResultDTO importParsedTransactions(List<TransactionDTO> transactions, Long accountId) {
        Optional<Account> accountOpt = accountService.getAccountById(accountId);
        if (accountOpt.isEmpty()) {
            throw new IllegalArgumentException("Account not found with ID: " + accountId);
        }
        Account account = accountOpt.get();
        ProcessingResult result = processParsedTransactions(transactions, account);

        return ImportResultDTO.builder()
                .message("PDF processing completed")
                .totalRecords(transactions.size())
                .importedRecords(result.importedCount)
                .duplicateRecords(result.duplicateCount)
                .failedRecords(result.failedCount)
                .build();
    }

    private ProcessingResult processParsedTransactions(List<TransactionDTO> transactions, Account account) {
        int importedCount = 0;
        int duplicateCount = 0;
        int failedCount = 0;
        List<Transaction> transactionsToSave = new ArrayList<>();

        for (TransactionDTO dto : transactions) {
            try {
                String hash = generateTransactionHash(dto, account);

                if (transactionRepository.existsByTransactionHash(hash)) {
                    duplicateCount++;
                    continue;
                }

                Transaction transaction = convertToTransaction(dto, account, hash);
                transactionsToSave.add(transaction);
                importedCount++;

                if (transactionsToSave.size() >= BATCH_SIZE) {
                    transactionRepository.saveAll(transactionsToSave);
                    transactionsToSave.clear();
                }
            } catch (Exception e) {
                failedCount++;
                System.out.println("Failed to process transaction: " + e.getMessage());
            }
        }

        if (!transactionsToSave.isEmpty()) {
            transactionRepository.saveAll(transactionsToSave);
        }

        return new ProcessingResult(importedCount, duplicateCount, failedCount);
    }

    private Transaction convertToTransaction(TransactionDTO dto, Account account, String hash) {
        Transaction transaction = new Transaction();
        transaction.setTransactionDateTime(dto.getTransactionDateTime());
        transaction.setDescription(dto.getDescription());

        // Use debitAmount and creditAmount instead of amount
        if (dto.getDebitAmount() != null) {
            transaction.setDebitAmount(dto.getDebitAmount());
        }
        if (dto.getCreditAmount() != null) {
            transaction.setCreditAmount(dto.getCreditAmount());
        }

        transaction.setIsExpense(dto.getIsExpense());
        transaction.setIsIncome(dto.getIsIncome());
        transaction.setAccount(account);

        // Set user - create a minimal User object with just the ID
        User user = new User();
        user.setId(authUtils.getCurrentUserId());
        transaction.setUser(user);

        transaction.setTransactionHash(hash);

        return transaction;
    }
}