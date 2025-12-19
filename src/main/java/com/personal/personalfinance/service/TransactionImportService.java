package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.ColumnMappingDTO;
import com.personal.personalfinance.dto.ImportResultDTO;
import com.personal.personalfinance.dto.TransactionDTO;
import com.personal.personalfinance.entity.Account;
import com.personal.personalfinance.entity.ExcelUploadSummary;
import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.repository.TransactionRepository;
import com.personal.personalfinance.repository.ExcelUploadSummaryRepository;
import com.personal.personalfinance.repository.AccountRepository;
import com.personal.personalfinance.util.AuthUtils;
import org.apache.commons.codec.digest.DigestUtils;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Transaction Import Service
 * 
 * Provides optimized transaction import functionality with column mapping.
 * Handles Excel file parsing, duplicate detection, batch processing, and template management.
 * 
 * @author Personal Finance System
 * @version 2.0 - Optimized Implementation
 */
@Service
@RequiredArgsConstructor
public class TransactionImportService {

    private static final int BATCH_SIZE = 100;

    private final UniversalExcelParserService universalExcelParserService;
    private final PDFParserService pdfParserService;
    private final AccountService accountService;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final ColumnMappingService columnMappingService;
    private final AutoCategorizationService autoCategorizationService;
    private final ExcelUploadSummaryRepository excelUploadSummaryRepository;
    private final AuthUtils authUtils;

    /**
     * Imports transactions from PDF file using column mapping configuration.
     *
     * @param file PDF file containing transaction data
     * @param accountId Target account identifier for transaction assignment
     * @param columnMapping Column mapping configuration and template settings
     * @return Import results containing statistics and error information
     * @throws IllegalArgumentException if account is not found or parameters are invalid
     */
    @Transactional
    public ImportResultDTO importPDFTransactionsWithMapping(MultipartFile file, Long accountId, ColumnMappingDTO columnMapping) {
        String fileName = file.getOriginalFilename();
        System.out.println("Starting PDF transaction import: file=" + fileName + ", accountId=" + accountId + ", template=" + columnMapping.getTemplateName());

        TransactionImportContext context = new TransactionImportContext(fileName, accountId, columnMapping);

        try {
            // Step 1: Validate account and parse PDF transactions using our enhanced parsing
            parsePDFTransactions(file, context);
            if (context.parsedTransactions.isEmpty()) {
                return handleEmptyFile(context);
            }

            // Step 2: Process duplicates and validate transactions
            processTransactionData(context);

            // Step 3: Save transactions in batches
            saveTransactionsInBatches(context);

            // Step 4: Save template if user requested
            saveColumnMappingTemplate(context);

            return buildImportSuccessResult(context);

        } catch (Exception e) {
            System.out.println("PDF transaction import failed for file " + fileName + ": " + e.getMessage());
            return buildImportErrorResult(context, e);
        }
    }

    /**
     * Imports transactions from Excel file using column mapping configuration.
     *
     * @param file Excel file containing transaction data (.xls or .xlsx)
     * @param accountId Target account identifier for transaction assignment
     * @param columnMapping Column mapping configuration and template settings
     * @return Import results containing statistics and error information
     * @throws IllegalArgumentException if account is not found or parameters are invalid
     */
    @Transactional
    public ImportResultDTO importTransactionsWithMapping(MultipartFile file, Long accountId, ColumnMappingDTO columnMapping) {
        String fileName = file.getOriginalFilename();
        System.out.println("Starting transaction import: file=" + fileName + ", accountId=" + accountId + ", template=" + columnMapping.getTemplateName());

        TransactionImportContext context = new TransactionImportContext(fileName, accountId, columnMapping);
        
        try {
            // Step 1: Validate account and parse transactions
            parseExcelTransactions(file, context);
            if (context.parsedTransactions.isEmpty()) {
                return handleEmptyFile(context);
            }

            // Step 2: Process duplicates and validate transactions
            processTransactionData(context);

            // Step 3: Save transactions in batches
            saveTransactionsInBatches(context);

            // Step 4: Save template if user requested
            saveColumnMappingTemplate(context);

            return buildImportSuccessResult(context);

        } catch (Exception e) {
            System.out.println("Transaction import failed for file " + fileName + ": " + e.getMessage());
            return buildImportErrorResult(context, e);
        }
    }

    /**
     * Step 1: Parse PDF file using enhanced PDF parser with column mapping
     */
    private void parsePDFTransactions(MultipartFile file, TransactionImportContext context) throws Exception {
        Account account = accountService.getAccountById(context.accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + context.accountId));

        context.account = account;

        // Use the enhanced PDF parser with column mapping support
        context.parsedTransactions = pdfParserService.parseWithMapping(
                file, context.columnMapping, account.getAccountNumber(), account.getBankName());

        System.out.println("Parsed " + context.parsedTransactions.size() + " transactions from PDF file " + context.fileName);
    }

    /**
     * Step 1: Parse Excel file using universal parser
     */
    private void parseExcelTransactions(MultipartFile file, TransactionImportContext context) throws Exception {
        Account account = accountService.getAccountById(context.accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + context.accountId));

        context.account = account;
        context.parsedTransactions = universalExcelParserService.parseWithMapping(
                file, context.columnMapping, account.getAccountNumber(), account.getBankName());

        System.out.println("Parsed " + context.parsedTransactions.size() + " transactions from " + context.fileName);
    }

    /**
     * Step 2: Process transactions for duplicates and create entities
     */
    private void processTransactionData(TransactionImportContext context) {
        // Generate unique transaction hashes
        Map<String, TransactionDTO> uniqueTransactions = new HashMap<>();
        for (TransactionDTO dto : context.parsedTransactions) {
            String hash = generateTransactionHashCode(dto, context.account);
            uniqueTransactions.put(hash, dto);
        }

        // Check for existing duplicates in database
        Set<String> existingHashes = transactionRepository.findExistingTransactionHashes(uniqueTransactions.keySet());
        
        // Create upload summary
        context.uploadSummary = createUploadSummaryRecord(context, uniqueTransactions.size(), existingHashes.size());

        // Convert valid transactions to entities
        for (Map.Entry<String, TransactionDTO> entry : uniqueTransactions.entrySet()) {
            String hash = entry.getKey();
            TransactionDTO dto = entry.getValue();

            if (existingHashes.contains(hash)) {
                context.duplicateCount++;
                continue;
            }

            try {
                Transaction transaction = convertDtoToTransaction(dto, hash, context.account, context.uploadSummary);
                
                // Apply auto-categorization
                if (autoCategorizationService != null) {
                    autoCategorizationService.autoCategorizeTrnsaction(transaction);
                }
                
                context.transactionsToSave.add(transaction);
                
            } catch (Exception e) {
                System.out.println("Failed to process transaction " + dto.getDescription() + ": " + e.getMessage());
                context.failedCount++;
                context.errors.add("Failed to process: " + dto.getDescription() + " - " + e.getMessage());
            }
        }

        context.importedCount = context.transactionsToSave.size();
        System.out.println("Processed transactions: " + context.importedCount + " to import, " + context.duplicateCount + " duplicates, " + context.failedCount + " failed");
    }

    /**
     * Step 3: Save transactions to database in batches
     */
    private void saveTransactionsInBatches(TransactionImportContext context) {
        if (context.transactionsToSave.isEmpty()) {
            return;
        }

        try {
            // Save all transactions in batches
            List<Transaction> batch = new ArrayList<>();
            for (Transaction transaction : context.transactionsToSave) {
                batch.add(transaction);
                
                if (batch.size() >= BATCH_SIZE) {
                    transactionRepository.saveAll(batch);
                    batch.clear();
                }
            }
            
            // Save remaining transactions
            if (!batch.isEmpty()) {
                transactionRepository.saveAll(batch);
            }

            // Update upload summary
            updateUploadSummaryFromContext(context);

            // Update account's last transaction date after successful import
            updateAccountLastTransactionDate(context);

            System.out.println("Successfully saved " + context.importedCount + " transactions");
            
        } catch (Exception e) {
            System.out.println("Failed to save transactions: " + e.getMessage());
            throw new RuntimeException("Database save failed: " + e.getMessage(), e);
        }
    }

    /**
     * Step 4: Simple template saving - only if import succeeded
     */
    private void saveColumnMappingTemplate(TransactionImportContext context) {
        boolean userRequestedSave = context.columnMapping.getSaveAsTemplate() != null && 
                                   context.columnMapping.getSaveAsTemplate();
        
        if (!userRequestedSave) {
            return; // No template saving needed
        }

        // Generate template name if missing
        if (context.columnMapping.getTemplateName() == null || context.columnMapping.getTemplateName().trim().isEmpty()) {
            String defaultName = String.format("%s Template", context.account.getBankName() != null ? 
                    context.account.getBankName() : "Bank");
            context.columnMapping.setTemplateName(defaultName);
        }


        // Save template directly - same transaction as import
        try {
            columnMappingService.createColumnMapping(context.columnMapping, context.accountId);
            System.out.println("✅ Saved template: " + context.columnMapping.getTemplateName() + " for account ID: " + context.accountId);
        } catch (Exception e) {
            System.out.println("❌ Failed to save template: " + e.getMessage());
            // Template save failure won't rollback the import
        }
    }

    /**
     * Handle empty file scenario
     */
    private ImportResultDTO handleEmptyFile(TransactionImportContext context) {
        // Still save template if user requested it
        if (context.columnMapping.getSaveAsTemplate() != null && context.columnMapping.getSaveAsTemplate()) {
            try {
                saveColumnMappingTemplate(context);
            } catch (Exception e) {
                System.out.println("Failed to save template for empty file: " + e.getMessage());
            }
        }

        return buildImportResult(context, "No valid transactions found in the file");
    }

    /**
     * Build successful import result
     */
    private ImportResultDTO buildImportSuccessResult(TransactionImportContext context) {
        String message;
        if (context.importedCount > 0) {
            message = String.format("Successfully imported %d transactions using template: %s", 
                    context.importedCount, context.columnMapping.getTemplateName());
        } else if (context.duplicateCount > 0) {
            message = "All transactions are duplicates - no new records imported";
        } else {
            message = "No transactions could be processed from the file";
        }

        return buildImportResult(context, message);
    }

    /**
     * Build error result
     */
    private ImportResultDTO buildImportErrorResult(TransactionImportContext context, Exception e) {
        return ImportResultDTO.builder()
                .fileName(context.fileName)
                .importedAt(LocalDateTime.now())
                .accountNumber(context.account != null ? context.account.getAccountNumber() : null)
                .bankName(context.account != null ? context.account.getBankName() : null)
                .totalRecords(0)
                .importedRecords(0)
                .duplicateRecords(0)
                .failedRecords(0)
                .message("Import failed: " + e.getMessage())
                .errors(context.errors)
                .build();
    }

    /**
     * Build import result DTO
     */
    private ImportResultDTO buildImportResult(TransactionImportContext context, String message) {
        return ImportResultDTO.builder()
                .fileName(context.fileName)
                .importedAt(LocalDateTime.now())
                .accountNumber(context.account.getAccountNumber())
                .bankName(context.account.getBankName())
                .totalRecords(context.parsedTransactions.size())
                .importedRecords(context.importedCount)
                .duplicateRecords(context.duplicateCount)
                .failedRecords(context.failedCount)
                .message(message)
                .errors(context.errors)
                .build();
    }

    /**
     * Create upload summary record
     */
    private ExcelUploadSummary createUploadSummaryRecord(TransactionImportContext context, int totalTransactions, int duplicateCount) {
        try {
            int expectedImports = totalTransactions - duplicateCount;
            return saveUploadSummaryRecord(context.parsedTransactions, context.fileName, expectedImports, duplicateCount, 0);
        } catch (Exception e) {
            System.out.println("Failed to create upload summary: " + e.getMessage());
            return null;
        }
    }

    /**
     * Update upload summary with final counts (context wrapper)
     */
    private void updateUploadSummaryFromContext(TransactionImportContext context) {
        if (context.uploadSummary != null) {
            try {
                updateUploadSummaryRecord(context.uploadSummary.getId(),
                        context.importedCount, context.duplicateCount, context.failedCount);
            } catch (Exception e) {
            System.out.println("Failed to update upload summary: " + e.getMessage());
            }
        }
    }

    /**
     * Update account's last transaction date after successful import
     */
    private void updateAccountLastTransactionDate(TransactionImportContext context) {
        if (context.transactionsToSave.isEmpty()) {
            return; // No transactions were saved, no need to update
        }

        try {
            // Find the latest transaction date from the imported transactions
            LocalDate latestTransactionDate = context.transactionsToSave.stream()
                    .map(t -> t.getTransactionDateTime().toLocalDate())
                    .filter(Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(null);

            if (latestTransactionDate != null && context.account != null) {
                // Update the account's lastTransactionDate
                context.account.setLastTransactionDate(latestTransactionDate);
                accountRepository.save(context.account);

                System.out.println("Updated account " + context.account.getId() +
                        " last transaction date to: " + latestTransactionDate);
            }
        } catch (Exception e) {
            System.out.println("Failed to update account last transaction date: " + e.getMessage());
            // This is not critical for the import process, so we don't throw an exception
        }
    }


    /**
     * Generate transaction hash for duplicate detection
     */
    private String generateTransactionHashCode(TransactionDTO dto, Account account) {
        String dataToHash = String.format("%s|%s|%s|%s|%s",
                account.getAccountNumber() != null ? account.getAccountNumber() : "",
                dto.getTransactionDateTime() != null ? dto.getTransactionDateTime().toString() : "",
                dto.getDebitAmount() != null ? dto.getDebitAmount().toString() : "0",
                dto.getCreditAmount() != null ? dto.getCreditAmount().toString() : "0",
                dto.getDescription() != null ? dto.getDescription() : ""
        );
        
        return DigestUtils.sha256Hex(dataToHash);
    }

    /**
     * Convert DTO to entity
     */
    private Transaction convertDtoToTransaction(TransactionDTO dto, String hash, Account account, ExcelUploadSummary summary) {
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
        if (summary != null) {
            transaction.setUploadSummaryId(summary.getId());
            System.out.println("Linked transaction to upload summary ID: " + summary.getId());
        }
        
        transaction.setUploadedAt(LocalDateTime.now());
        
        // Set intelligent defaults for isExpense and isIncome based on transaction amounts
        boolean hasDebit = dto.getDebitAmount() != null && dto.getDebitAmount().compareTo(BigDecimal.ZERO) > 0;
        boolean hasCredit = dto.getCreditAmount() != null && dto.getCreditAmount().compareTo(BigDecimal.ZERO) > 0;
        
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
        
        return transaction;
    }

    /**
     * Save upload summary record
     */
    private ExcelUploadSummary saveUploadSummaryRecord(List<TransactionDTO> parsedTransactions, String fileName, 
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
     * Update upload summary with final counts
     */
    private void updateUploadSummaryRecord(Long uploadSummaryId, int importedCount, int duplicateCount, int failedCount) {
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

    /**
     * Internal context class to hold import state
     * This replaces multiple method parameters and makes the code cleaner
     */
    private static class TransactionImportContext {
        final String fileName;
        final Long accountId;
        final ColumnMappingDTO columnMapping;
        final List<String> errors = new ArrayList<>();
        
        Account account;
        List<TransactionDTO> parsedTransactions = new ArrayList<>();
        List<Transaction> transactionsToSave = new ArrayList<>();
        ExcelUploadSummary uploadSummary;
        
        int importedCount = 0;
        int duplicateCount = 0;
        int failedCount = 0;

        TransactionImportContext(String fileName, Long accountId, ColumnMappingDTO columnMapping) {
            this.fileName = fileName;
            this.accountId = accountId;
            this.columnMapping = columnMapping;
        }
    }
}