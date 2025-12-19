package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.ColumnMappingDTO;
import com.personal.personalfinance.dto.ExcelPreviewDTO;
import com.personal.personalfinance.dto.TransactionDTO;
import com.personal.personalfinance.dto.AccountDTO;
import lombok.RequiredArgsConstructor;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.*;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Optional;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UniversalExcelParserService {
    
    
    private final AccountService accountService;
    private final ColumnMappingService columnMappingService;
    
    private static final int MAX_PREVIEW_ROWS = 30;
    private static final int MAX_ANALYSIS_ROWS = 50;
    
    // Enhanced date patterns for parsing - ordered by frequency in Indian banking  
    private static final Map<String, DateTimeFormatter> COMMON_DATE_FORMATTERS;
    
    static {
        Map<String, DateTimeFormatter> formatters = new HashMap<>();
        
        // DateTime formats first (for PDF parsing) - CRITICAL FOR NEO COINS PDF
        formatters.put("dd/MM/yyyy HH:mm:ss", DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
        formatters.put("d/MM/yyyy HH:mm:ss", DateTimeFormatter.ofPattern("d/MM/yyyy HH:mm:ss"));
        formatters.put("dd/M/yyyy HH:mm:ss", DateTimeFormatter.ofPattern("dd/M/yyyy HH:mm:ss"));
        formatters.put("d/M/yyyy HH:mm:ss", DateTimeFormatter.ofPattern("d/M/yyyy HH:mm:ss"));
        formatters.put("dd/MM/yyyy H:mm:ss", DateTimeFormatter.ofPattern("dd/MM/yyyy H:mm:ss"));
        formatters.put("dd/MM/yyyy HH:mm", DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        
        // Indian formats (most common)
        formatters.put("dd/MM/yyyy", DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        formatters.put("d/MM/yyyy", DateTimeFormatter.ofPattern("d/MM/yyyy"));
        formatters.put("dd/M/yyyy", DateTimeFormatter.ofPattern("dd/M/yyyy"));
        formatters.put("d/M/yyyy", DateTimeFormatter.ofPattern("d/M/yyyy"));
        formatters.put("dd/MM/yy", DateTimeFormatter.ofPattern("dd/MM/yy"));
        formatters.put("d/MM/yy", DateTimeFormatter.ofPattern("d/MM/yy"));
        formatters.put("dd/M/yy", DateTimeFormatter.ofPattern("dd/M/yy"));
        formatters.put("d/M/yy", DateTimeFormatter.ofPattern("d/M/yy"));
        
        // Dash and dot formats
        formatters.put("dd-MM-yyyy", DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        formatters.put("dd.MM.yyyy", DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        formatters.put("d-MM-yyyy", DateTimeFormatter.ofPattern("d-MM-yyyy"));
        formatters.put("d.MM.yyyy", DateTimeFormatter.ofPattern("d.MM.yyyy"));
        formatters.put("dd-MM-yy", DateTimeFormatter.ofPattern("dd-MM-yy"));
        formatters.put("dd.MM.yy", DateTimeFormatter.ofPattern("dd.MM.yy"));
        
        // Text month formats - THESE ARE KEY FOR THE dd-MMM-yyyy DETECTION!
        formatters.put("dd-MMM-yyyy", DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH));
        formatters.put("dd MMM yyyy", DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH));
        formatters.put("d-MMM-yyyy", DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH));
        formatters.put("d MMM yyyy", DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH));
        formatters.put("dd-MMM-yy", DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH));
        formatters.put("dd MMM yy", DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH));
        
        // International formats
        formatters.put("yyyy-MM-dd", DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        formatters.put("MM/dd/yyyy", DateTimeFormatter.ofPattern("MM/dd/yyyy"));
        formatters.put("MM-dd-yyyy", DateTimeFormatter.ofPattern("MM-dd-yyyy"));
        
        // Alternative formats
        formatters.put("yyyy/MM/dd", DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        formatters.put("yyyyMMdd", DateTimeFormatter.ofPattern("yyyyMMdd"));
        
        COMMON_DATE_FORMATTERS = Collections.unmodifiableMap(formatters);
    }
    
    // Enhanced banking terminology for better column detection
    private static final Map<String, Set<String>> ENHANCED_FIELD_PATTERNS = Map.of(
        "transactionDate", Set.of(
            // English terms
            "date", "transaction date", "txn date", "posting date", "process date",
            // Hindi/Regional terms
            "tarikh", "दिनांक", "तारीख",
            // Banking specific
            "stmt date", "value date", "tran date"
        ),
        
        "description", Set.of(
            // English terms
            "description", "narration", "particulars", "details", "remarks", "memo",
            "transaction details", "txn details", "transaction description",
            // Banking specific
            "chq details", "transfer details", "payment details",
            // UPI/Digital banking
            "upi ref", "imps ref", "neft details",
            // Hindi/Regional
            "विवरण", "टिप्पणी"
        ),
        
        "debitAmount", Set.of(
            // English terms
            "debit", "withdrawal", "dr", "debit amount", "withdrawn", "paid",
            "outgoing", "expense", "charge", "fee",
            // Banking specific
            "dr amt", "wd amt", "debited", "minus",
            // Hindi/Regional
            "नामे", "निकासी"
        ),
        
        "creditAmount", Set.of(
            // English terms
            "credit", "deposit", "cr", "credit amount", "deposited", "received",
            "incoming", "income", "salary", "transfer in",
            // Banking specific
            "cr amt", "dep amt", "credited", "plus",
            // Hindi/Regional
            "जमा", "आय"
        ),

        "amount", Set.of(
            // Unified amount columns (common in PDFs)
            "amount", "amt", "transaction amount", "txn amount", "value",
            // Generic amount indicators
            "sum", "total", "rupees", "rs"
        ),

        "transactionType", Set.of(
            // Transaction type indicators
            "type", "transaction type", "txn type", "tran type",
            // Dr/Cr pattern variations  
            "cr/dr", "credit/debit", "dr/cr", "debit/credit",
            "cr dr", "dr cr", "credit debit", "debit credit",
            // Single letter indicators
            "dr", "cr", "d/c", "c/d",
            // Full words
            "credit", "debit", "indicator", "flag", "mode", "sign",
            // Banking terms
            "transaction indicator", "balance type", "entry type"
        ),
        
        "referenceNumber", Set.of(
            "reference", "ref", "ref no", "reference number", "transaction ref",
            "cheque", "check", "chq no", "cheque no", "instrument no",
            "utr", "rrn", "transaction id", "txn id", "ref id"
        )
    );
    
    public ExcelPreviewDTO generatePreview(MultipartFile file, Long accountId) throws IOException {
        System.out.println("Generating Excel preview for file: " + file.getOriginalFilename() + " with account ID: " + accountId);
        
        // Look up user's preferred column mapping for this account
        ColumnMappingDTO preferredMapping = findPreferredColumnMapping(accountId);
        if (preferredMapping != null) {
            System.out.println("Found preferred column mapping: " + preferredMapping.getTemplateName() + " for account " + accountId);
            return generatePreviewWithTemplate(file, convertColumnMappingToJson(preferredMapping));
        }
        
        System.out.println("No preferred column mapping found for account " + accountId + ", using auto-detection");
        
        try (InputStream inputStream = file.getInputStream()) {
            Workbook workbook = createWorkbook(inputStream, file.getOriginalFilename());
            Sheet sheet = workbook.getSheetAt(0);
            
            List<List<String>> previewRows = new ArrayList<>();
            List<Integer> suggestedHeaderRows = new ArrayList<>();
            
            int maxRows = Math.min(MAX_PREVIEW_ROWS, sheet.getLastRowNum() + 1);
            System.out.println("Analyzing first " + maxRows + " rows for headers and field suggestions");
            
            // Extract preview rows and identify potential headers
            for (int i = 0; i < maxRows; i++) {
                Row row = sheet.getRow(i);
                List<String> rowData = extractRowData(row);
                previewRows.add(rowData);

                // Check if this row looks like headers
                if (isLikelyHeaderRow(rowData)) {
                    suggestedHeaderRows.add(i);
                }
            }

            // Debug: Show original Excel structure
            int originalColumnCount = sheet.getRow(0) != null ? (int) sheet.getRow(0).getLastCellNum() : 0;
            System.out.println("🔍 ORIGINAL Excel structure: " + originalColumnCount + " physical columns");
            if (!previewRows.isEmpty()) {
                System.out.println("🔍 PREVIEW row sizes: " + previewRows.stream().limit(3).map(row -> String.valueOf(row.size())).collect(java.util.stream.Collectors.joining(", ")));
                System.out.println("🔍 FIRST few rows content: ");
                for (int i = 0; i < Math.min(3, previewRows.size()); i++) {
                    System.out.println("   Row " + i + ": " + previewRows.get(i));
                }
            }

            // Check for delimited data in single column and expand if needed
            previewRows = expandDelimitedColumns(previewRows);
            int actualColumnCount = previewRows.isEmpty() ? 0 : previewRows.get(0).size();
            System.out.println("📊 AFTER expansion: " + actualColumnCount + " columns detected");

            // Generate field suggestions
            int headerRowToUse = suggestedHeaderRows.isEmpty() ? 0 : suggestedHeaderRows.get(0);
            System.out.println("Generating field suggestions using header row index: " + headerRowToUse);
            Map<String, ExcelPreviewDTO.FieldSuggestion> fieldSuggestions =
                generateFieldSuggestions(previewRows, headerRowToUse);
            System.out.println("Generated " + fieldSuggestions.size() + " field suggestions: " + fieldSuggestions.keySet());

            // CRITICAL FIX: Ensure column count matches field suggestion count
            // If we have more field suggestions than detected columns, use the field suggestion count
            // This handles cases where field detection is more sophisticated than column detection
            int finalColumnCount = Math.max(actualColumnCount, fieldSuggestions.size());
            System.out.println("📊 FINAL DECISION: Using " + finalColumnCount + " columns (was " + actualColumnCount + ", suggestions " + fieldSuggestions.size() + ")");
            
            workbook.close();
            
            return ExcelPreviewDTO.builder()
                .fileName(file.getOriginalFilename())
                .headers(previewRows.isEmpty() ? new ArrayList<>() : previewRows.get(0))
                .previewRows(previewRows)
                .totalRows(sheet.getLastRowNum() + 1)
                .totalColumns(finalColumnCount) // Use final calculated column count that matches field suggestions
                .suggestedHeaderRows(suggestedHeaderRows)
                .fieldSuggestions(fieldSuggestions)
                .build();
        }
    }
    
    /**
     * Generate Excel preview with template context for optimized processing
     */
    public ExcelPreviewDTO generatePreviewWithTemplate(MultipartFile file, String templateDataJson) throws IOException {
        System.out.println("Generating template-aware Excel preview for file: " + file.getOriginalFilename());
        
        try (InputStream inputStream = file.getInputStream()) {
            Workbook workbook = createWorkbook(inputStream, file.getOriginalFilename());
            Sheet sheet = workbook.getSheetAt(0);
            
            // Parse template data
            ColumnMappingDTO templateMapping = parseTemplateData(templateDataJson);
            System.out.println("Using template '" + templateMapping.getTemplateName() + "' for preview generation");
            
            List<List<String>> previewRows = new ArrayList<>();
            List<Integer> suggestedHeaderRows = new ArrayList<>();
            
            // Use template's header row or default to 0
            int headerRowIndex = templateMapping.getHeaderRowIndex() != null ? templateMapping.getHeaderRowIndex() : 0;
            
            // Extract preview rows starting from header row
            int maxRows = Math.min(MAX_PREVIEW_ROWS + headerRowIndex, sheet.getLastRowNum() + 1);
            System.out.println("Extracting " + (maxRows - headerRowIndex) + " preview rows starting from header row " + headerRowIndex);
            
            for (int i = headerRowIndex; i < maxRows; i++) {
                Row row = sheet.getRow(i);
                List<String> rowData = extractRowData(row);
                previewRows.add(rowData);
                
                // Mark the template's header row as suggested
                if (i == headerRowIndex) {
                    suggestedHeaderRows.add(i - headerRowIndex); // Adjust index for preview rows
                }
            }
            
            // Generate field suggestions based on template mapping
            Map<String, ExcelPreviewDTO.FieldSuggestion> fieldSuggestions =
                generateTemplateBasedSuggestions(previewRows, templateMapping, 0); // Header row is now at index 0 in preview

            System.out.println("Generated " + fieldSuggestions.size() + " template-based field suggestions for template '" + templateMapping.getTemplateName() + "'");

            // Calculate final column count - use max of physical columns and field suggestions
            int physicalColumns = sheet.getRow(headerRowIndex) != null ? (int) sheet.getRow(headerRowIndex).getLastCellNum() : 0;
            int finalColumnCount = Math.max(physicalColumns, fieldSuggestions.size());
            System.out.println("📊 Template-based final column count: " + finalColumnCount + " (physical: " + physicalColumns + ", suggestions: " + fieldSuggestions.size() + ")");

            workbook.close();

            return ExcelPreviewDTO.builder()
                .fileName(file.getOriginalFilename())
                .headers(previewRows.isEmpty() ? new ArrayList<>() : previewRows.get(0))
                .previewRows(previewRows)
                .totalRows(sheet.getLastRowNum() + 1)
                .totalColumns(finalColumnCount) // Use calculated column count that matches field suggestions
                .suggestedHeaderRows(suggestedHeaderRows)
                .fieldSuggestions(fieldSuggestions)
                .build();
        }
    }
    
    /**
     * Parse template data JSON into ColumnMappingDTO
     */
    private ColumnMappingDTO parseTemplateData(String templateDataJson) {
        try {
            System.out.println("Parsing template data: " + templateDataJson);
            
            ColumnMappingDTO mapping = new ColumnMappingDTO();
            
            // Extract basic template info (simplified JSON parsing)
            if (templateDataJson.contains("\"templateName\"")) {
                String templateName = extractJsonValue(templateDataJson, "templateName");
                mapping.setTemplateName(templateName);
                System.out.println("Extracted template name: " + templateName);
            }
            
            // Extract header and data row indices
            String headerRowStr = extractJsonValue(templateDataJson, "headerRowIndex");
            if (headerRowStr != null) {
                mapping.setHeaderRowIndex(Integer.parseInt(headerRowStr));
            } else {
                mapping.setHeaderRowIndex(0);
            }
            
            String dataRowStr = extractJsonValue(templateDataJson, "dataStartRowIndex");
            if (dataRowStr != null) {
                mapping.setDataStartRowIndex(Integer.parseInt(dataRowStr));
            } else {
                mapping.setDataStartRowIndex(1);
            }
            
            return mapping;
            
        } catch (Exception e) {
            System.out.println("Failed to parse template data, using default mapping: " + e.getMessage());
            ColumnMappingDTO defaultMapping = new ColumnMappingDTO();
            defaultMapping.setTemplateName("Default");
            defaultMapping.setHeaderRowIndex(0);
            defaultMapping.setDataStartRowIndex(1);
            return defaultMapping;
        }
    }
    
    /**
     * Simple JSON value extraction utility
     */
    private String extractJsonValue(String json, String key) {
        String searchPattern = "\"" + key + "\"\\s*:\\s*\"?([^\"\\},]+)\"?";
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(searchPattern);
        java.util.regex.Matcher matcher = pattern.matcher(json);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return null;
    }
    
    /**
     * Generate field suggestions based on template mapping
     */
    private Map<String, ExcelPreviewDTO.FieldSuggestion> generateTemplateBasedSuggestions(
            List<List<String>> previewRows, ColumnMappingDTO templateMapping, int headerRowIndex) {
        
        Map<String, ExcelPreviewDTO.FieldSuggestion> suggestions = new HashMap<>();
        
        if (previewRows.isEmpty() || headerRowIndex >= previewRows.size()) {
            return suggestions;
        }
        
        List<String> headers = previewRows.get(headerRowIndex);
        System.out.println("Using template-based suggestions for headers: " + headers);
        
        // Since we have a template, we can provide high-confidence suggestions
        // For now, use the standard suggestion logic but with higher confidence
        // In a full implementation, you'd parse the template's fieldMappings from JSON
        
        for (int colIndex = 0; colIndex < headers.size(); colIndex++) {
            String header = headers.get(colIndex);
            if (header != null && !header.trim().isEmpty()) {
                List<String> sampleValues = getSampleValues(previewRows, colIndex, headerRowIndex + 1);
                ExcelPreviewDTO.FieldSuggestion suggestion = suggestFieldMapping(header.toLowerCase(), sampleValues, colIndex);
                
                if (suggestion != null) {
                    // Boost confidence for template-based suggestions
                    suggestion = ExcelPreviewDTO.FieldSuggestion.builder()
                        .fieldName(suggestion.getFieldName())
                        .columnIndex(suggestion.getColumnIndex())
                        .confidence(Math.min(0.95, suggestion.getConfidence() + 0.2)) // Higher confidence with template
                        .reason("Template-guided suggestion: " + suggestion.getReason())
                        .sampleValues(suggestion.getSampleValues())
                        .detectedDateFormat(suggestion.getDetectedDateFormat())
                        .formatConfidence(suggestion.getFormatConfidence())
                        .formatReason(suggestion.getFormatReason())
                        .build();
                    
                    suggestions.put(suggestion.getFieldName(), suggestion);
                    System.out.println("Template-guided suggestion: " + suggestion.getFieldName() + " -> column " + colIndex + " (" + header + ")");
                }
            }
        }
        
        return suggestions;
    }
    
    public List<TransactionDTO> parseWithMapping(MultipartFile file, ColumnMappingDTO mapping, 
                                               String accountNumber, String bankName) throws IOException {
        
        System.out.println("Parsing Excel file " + file.getOriginalFilename() + " with custom column mapping: " + mapping.getTemplateName());
        
        if (!mapping.isComplete()) {
            throw new IllegalArgumentException("Column mapping is incomplete. Required fields: transactionDate, description, and at least one amount field");
        }
        
        List<TransactionDTO> transactions = new ArrayList<>();
        
        try (InputStream inputStream = file.getInputStream()) {
            Workbook workbook = createWorkbook(inputStream, file.getOriginalFilename());
            Sheet sheet = workbook.getSheetAt(0);
            
            // Use smart data start detection based on header row + first valid transaction date
            int dataStartRow;
            if (mapping.getDataStartRowIndex() != null) {
                // Manual override - user specified exact start row
                dataStartRow = mapping.getDataStartRowIndex();
                System.out.println("Using manual data start row: " + dataStartRow);
            } else {
                // Smart detection - find first row with valid transaction date after header
                int headerRowIndex = mapping.getHeaderRowIndex() != null ? mapping.getHeaderRowIndex() : 0;
                dataStartRow = findFirstDataRowAfterHeader(sheet, headerRowIndex, mapping);
                System.out.println("Smart detection: data starts at row " + dataStartRow + " (after header row " + headerRowIndex + ")");
            }
            
            System.out.println("Starting data parsing from row: " + dataStartRow);
            
            for (int i = dataStartRow; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null || isEmptyRow(row)) {
                    continue;
                }
                
                TransactionDTO transaction = parseTransactionRow(row, mapping, accountNumber, bankName, file.getOriginalFilename());
                if (transaction != null) {
                    transactions.add(transaction);
                }
            }
            
            workbook.close();
            
            System.out.println("Successfully parsed " + transactions.size() + " transactions using universal parser from file: " + file.getOriginalFilename());
            
            return transactions;
        }
    }
    
    private TransactionDTO parseTransactionRow(Row row, ColumnMappingDTO mapping, 
                                             String accountNumber, String bankName, String fileName) {
        try {
            TransactionDTO.TransactionDTOBuilder builder = TransactionDTO.builder()
;
            
            // Parse required fields
            LocalDateTime transactionDateTime = parseDateTimeFromExcelRow(row, mapping);
            if (transactionDateTime == null) {
                System.out.println("Skipping row " + row.getRowNum() + " - invalid transaction datetime");
                return null;
            }
            builder.transactionDateTime(transactionDateTime);
            
            String description = getCellValueAsString(row.getCell(mapping.getFieldMappings().get("description")));
            if (description == null || description.trim().isEmpty()) {
                System.out.println("Skipping row " + row.getRowNum() + " - empty description");
                return null;
            }

            // Extract time from description if present and update transaction datetime
            LocalTime extractedTime = extractTimeFromDescription(description.trim());
            if (extractedTime != null && transactionDateTime != null) {
                transactionDateTime = transactionDateTime.toLocalDate().atTime(extractedTime);
                System.out.println("Extracted time " + extractedTime + " from description: " + description);
                // Remove time from description to clean it up
                description = removeTimeFromDescription(description.trim());
                // Update the transaction datetime with the extracted time
                builder.transactionDateTime(transactionDateTime);
            } else {
                // Even if no time was extracted, still clean up the description in case it's a pure timestamp
                description = removeTimeFromDescription(description.trim());
            }

            // Skip transaction if description is empty after timestamp removal
            if (description == null || description.trim().isEmpty()) {
                System.out.println("Skipping row " + row.getRowNum() + " - description is empty after timestamp cleanup");
                return null;
            }

            builder.description(description.trim());
            
            // Parse amount fields - support both separate and unified amount approaches
            BigDecimal debitAmount = null;
            BigDecimal creditAmount = null;

            // APPROACH 1: Traditional separate debit/credit columns (Excel approach)
            if (mapping.getFieldMappings().containsKey("debitAmount")) {
                debitAmount = parseAmount(row, mapping.getFieldMappings().get("debitAmount"));
                builder.debitAmount(debitAmount);
            }

            if (mapping.getFieldMappings().containsKey("creditAmount")) {
                creditAmount = parseAmount(row, mapping.getFieldMappings().get("creditAmount"));
                builder.creditAmount(creditAmount);
            }

            // APPROACH 2: Unified amount + transaction type (PDF/modern approach)
            if (mapping.getFieldMappings().containsKey("amount")) {
                BigDecimal unifiedAmount = parseAmount(row, mapping.getFieldMappings().get("amount"));
                
                if (unifiedAmount != null && unifiedAmount.compareTo(BigDecimal.ZERO) > 0) {
                    boolean isAmountCredit = false;
                    boolean isAmountDebit = false;
                    
                    // Strategy 1: Check for explicit transaction type column (DR/CR indicator)
                    if (mapping.getFieldMappings().containsKey("transactionType")) {
                        String transactionType = getCellValueAsString(row.getCell(mapping.getFieldMappings().get("transactionType")));
                        if (transactionType != null && !transactionType.trim().isEmpty()) {
                            String typeIndicator = transactionType.toLowerCase().trim();
                            
                            // Enhanced DR/CR detection patterns
                            if (typeIndicator.equals("cr") || typeIndicator.equals("credit") || 
                                typeIndicator.equals("c") || typeIndicator.contains("credit")) {
                                isAmountCredit = true;
                                System.out.println("Transaction type '" + transactionType + "' indicates CREDIT");
                            } else if (typeIndicator.equals("dr") || typeIndicator.equals("debit") || 
                                      typeIndicator.equals("d") || typeIndicator.contains("debit")) {
                                isAmountDebit = true;
                                System.out.println("Transaction type '" + transactionType + "' indicates DEBIT");
                            } else {
                                System.out.println("Unknown transaction type indicator: '" + transactionType + "', using fallback logic");
                            }
                        }
                    }
                    
                    // Strategy 2: Check for Cr/Dr indicators in the amount column itself
                    if (!isAmountCredit && !isAmountDebit) {
                        ParsedAmount parsedAmount = parseAmountWithType(row, mapping.getFieldMappings().get("amount"));
                        if (parsedAmount != null) {
                            isAmountCredit = parsedAmount.isCredit;
                            isAmountDebit = parsedAmount.isDebit;
                            if (parsedAmount.amount != null) {
                                unifiedAmount = parsedAmount.amount; // Use cleaned amount
                            }
                        }
                    }
                    
                    // Strategy 3: Context analysis if no explicit indicators found
                    if (!isAmountCredit && !isAmountDebit) {
                        String desc = description.toLowerCase();
                        boolean isLikelyDebit = desc.contains("withdraw") || desc.contains("payment") ||
                                               desc.contains("purchase") || desc.contains("fee") ||
                                               desc.contains("charge") || desc.contains("debit") ||
                                               desc.contains("transfer out") || desc.contains("emi") ||
                                               desc.contains("atm") || desc.contains("pos");

                        boolean isLikelyCredit = desc.contains("deposit") || desc.contains("salary") ||
                                                desc.contains("credit") || desc.contains("refund") ||
                                                desc.contains("transfer in") || desc.contains("interest") ||
                                                desc.contains("dividend") || desc.contains("bonus");

                        if (isLikelyCredit) {
                            isAmountCredit = true;
                            System.out.println("Context analysis: description indicates CREDIT");
                        } else {
                            // Default to debit for unclear cases
                            isAmountDebit = true;
                            System.out.println("Context analysis: defaulting to DEBIT (no clear credit indicators)");
                        }
                    }
                    
                    // Assign amount based on determined type
                    if (isAmountCredit) {
                        creditAmount = unifiedAmount;
                        builder.creditAmount(creditAmount);
                        System.out.println("Unified amount " + unifiedAmount + " assigned as CREDIT");
                    } else if (isAmountDebit) {
                        debitAmount = unifiedAmount;
                        builder.debitAmount(debitAmount);
                        System.out.println("Unified amount " + unifiedAmount + " assigned as DEBIT");
                    }
                }
            }

            // Validate that at least one amount is present
            if ((debitAmount == null || debitAmount.compareTo(BigDecimal.ZERO) == 0) &&
                (creditAmount == null || creditAmount.compareTo(BigDecimal.ZERO) == 0)) {
                System.out.println("Skipping row " + row.getRowNum() + " - no valid amounts");
                return null;
            }
            
            // Parse optional fields
            if (mapping.getFieldMappings().containsKey("referenceNumber")) {
                String refNumber = getCellValueAsString(row.getCell(mapping.getFieldMappings().get("referenceNumber")));
                builder.referenceNumber(refNumber);
            }
            
            if (mapping.getFieldMappings().containsKey("remarks")) {
                String remarks = getCellValueAsString(row.getCell(mapping.getFieldMappings().get("remarks")));
                builder.remarks(remarks);
            }
            
            // Set default expense/income flags based on amounts
            boolean isExpense = debitAmount != null && debitAmount.compareTo(BigDecimal.ZERO) > 0;
            boolean isIncome = creditAmount != null && creditAmount.compareTo(BigDecimal.ZERO) > 0;
            
            builder.isExpense(isExpense);
            builder.isIncome(isIncome);
            
            return builder.build();
            
        } catch (Exception e) {
            System.out.println("Error parsing row " + row.getRowNum() + ": " + e.getMessage());
            return null;
        }
    }
    
    private LocalDate parseDate(Row row, Integer columnIndex, String dateFormat) {
        if (columnIndex == null || columnIndex < 0) return null;
        
        Cell cell = row.getCell(columnIndex);
        if (cell == null) return null;
        
        // Try to parse as Excel date first
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        
        // Try to parse as string with various formats
        String cellValue = getCellValueAsString(cell);
        if (cellValue == null || cellValue.trim().isEmpty()) return null;
        
        cellValue = cellValue.trim();
        
        // Try specific format first if provided
        if (dateFormat != null) {
            try {
                LocalDate parsedDate = LocalDate.parse(cellValue, DateTimeFormatter.ofPattern(dateFormat));
                // Fix 2-digit year issue: if parsed year is in the future (like 2025 when we expect 2024), adjust it
                return adjustParsedDateYear(parsedDate, dateFormat);
            } catch (DateTimeParseException e) {
                System.out.println("Failed to parse date '" + cellValue + "' with format '" + dateFormat + "', trying common formats");
            }
        }
        
        // Enhanced: Try to detect optimal format first
        DateTimeFormatter detectedFormatter = detectOptimalDateFormat(cellValue);
        if (detectedFormatter != null) {
            try {
                LocalDate parsedDate = LocalDate.parse(cellValue, detectedFormatter);
                // For detected formats, assume it might be a 2-digit year format and adjust if needed
                String assumedFormat = detectFormatPattern(cellValue);
                return adjustParsedDateYear(parsedDate, assumedFormat);
            } catch (DateTimeParseException ignored) {
                // Continue with fallback
            }
        }
        
        // Try common formats
        for (Map.Entry<String, DateTimeFormatter> entry : COMMON_DATE_FORMATTERS.entrySet()) {
            try {
                LocalDate parsedDate = LocalDate.parse(cellValue, entry.getValue());
                // Fix 2-digit year issue for all formats
                return adjustParsedDateYear(parsedDate, entry.getKey());
            } catch (DateTimeParseException ignored) {
                // Try next format
            }
        }
        
        System.out.println("Unable to parse date: " + cellValue);
        return null;
    }

    /**
     * Adjust parsed date year to handle 2-digit year issues
     * Bank statements typically contain recent dates, so if a 2-digit year results in a future date,
     * we assume it should be in the previous century.
     */
    private LocalDate adjustParsedDateYear(LocalDate parsedDate, String dateFormat) {
        // Only adjust for 2-digit year formats
        if (dateFormat != null && dateFormat.contains("yy") && !dateFormat.contains("yyyy")) {
            int currentYear = LocalDate.now().getYear();
            int parsedYear = parsedDate.getYear();

            // If parsed year is more than 1 year in the future, likely needs adjustment
            if (parsedYear > currentYear + 1) {
                // Subtract 100 years to move from 20xx to 19xx or appropriate century
                LocalDate adjustedDate = parsedDate.minusYears(100);
                System.out.println("Adjusted 2-digit year: " + parsedDate + " -> " + adjustedDate + " (format: " + dateFormat + ")");
                return adjustedDate;
            }
        }
        return parsedDate;
    }

    /**
     * Parse datetime from Excel row (date and optional time columns)
     */
    private LocalDateTime parseDateTimeFromExcelRow(Row row, ColumnMappingDTO mapping) {
        // Get date column
        Integer dateColumnIndex = mapping.getFieldMappings().get("transactionDate");
        if (dateColumnIndex == null) {
            return null;
        }

        LocalDate date = parseDate(row, dateColumnIndex, mapping.getDateFormat("transactionDate"));
        if (date == null) {
            return null;
        }

        // Check if there's a separate time column
        Integer timeColumnIndex = mapping.getFieldMappings().get("transactionTime");
        LocalTime time = LocalTime.of(0, 0, 0); // Default to midnight

        if (timeColumnIndex != null) {
            Cell timeCell = row.getCell(timeColumnIndex);
            if (timeCell != null) {
                String timeString = getCellValueAsString(timeCell);
                if (timeString != null && !timeString.trim().isEmpty()) {
                    time = parseTimeFromString(timeString.trim());
                }
            }
        }

        return LocalDateTime.of(date, time);
    }

    /**
     * Parse time from string using common time formats
     */
    private LocalTime parseTimeFromString(String timeString) {
        if (timeString == null || timeString.trim().isEmpty()) {
            return LocalTime.of(0, 0, 0);
        }

        try {
            // Common time formats
            DateTimeFormatter[] timeFormatters = {
                DateTimeFormatter.ofPattern("HH:mm:ss"),
                DateTimeFormatter.ofPattern("HH:mm"),
                DateTimeFormatter.ofPattern("H:mm:ss"),
                DateTimeFormatter.ofPattern("H:mm"),
                DateTimeFormatter.ofPattern("hh:mm:ss a"),
                DateTimeFormatter.ofPattern("hh:mm a"),
                DateTimeFormatter.ofPattern("h:mm:ss a"),
                DateTimeFormatter.ofPattern("h:mm a")
            };

            for (DateTimeFormatter formatter : timeFormatters) {
                try {
                    return LocalTime.parse(timeString, formatter);
                } catch (Exception ignored) {
                }
            }

            System.out.println("Failed to parse time: " + timeString + ", using default 00:00:00");
            return LocalTime.of(0, 0, 0);

        } catch (Exception e) {
            System.out.println("Exception parsing time: " + timeString + " - " + e.getMessage());
            return LocalTime.of(0, 0, 0);
        }
    }

    /**
     * Detect the format pattern from a date string for year adjustment purposes
     */
    private String detectFormatPattern(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) return null;

        String cleaned = dateStr.trim();
        String[] parts = cleaned.split("[/\\-.\\s]+");

        if (parts.length == 3) {
            // Check if year part is 2 digits
            for (String part : parts) {
                if (part.length() == 2 && part.matches("\\d{2}")) {
                    // Assume it contains a 2-digit year
                    if (cleaned.contains("/")) return "dd/MM/yy";
                    if (cleaned.contains("-")) return "dd-MM-yy";
                    if (cleaned.contains(".")) return "dd.MM.yy";
                }
            }
        }
        return null;
    }

    /**
     * Detect the optimal date format based on the structure of the date string
     */
    private DateTimeFormatter detectOptimalDateFormat(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) return null;
        
        String cleaned = dateStr.trim();
        
        try {
            // Detect separators
            char separator = '/';
            if (cleaned.contains("-")) separator = '-';
            else if (cleaned.contains(".")) separator = '.';
            else if (cleaned.contains(" ")) separator = ' ';
            
            // Count parts
            String[] parts = cleaned.split("[/\\\\-.\\\\s]+");
            if (parts.length != 3) return null;
            
            // Analyze part lengths and content
            int[] lengths = {parts[0].length(), parts[1].length(), parts[2].length()};
            
            // Detect year position (4 digits or position)
            int yearPos = -1;
            for (int i = 0; i < 3; i++) {
                if (lengths[i] == 4) {
                    yearPos = i;
                    break;
                } else if (lengths[i] == 2) {
                    try {
                        int value = Integer.parseInt(parts[i]);
                        if (value > 31) { // Likely year (e.g., 99, 23)
                            yearPos = i;
                            break;
                        }
                    } catch (NumberFormatException ignored) {
                        // Continue checking
                    }
                }
            }
            
            // If no year found, assume last position for DD/MM/YY format
            if (yearPos == -1) yearPos = 2;
            
            // Detect if month is text
            boolean hasTextMonth = false;
            for (String part : parts) {
                if (part.matches(".*[a-zA-Z].*")) {
                    hasTextMonth = true;
                    break;
                }
            }
            
            // Build format pattern
            StringBuilder pattern = new StringBuilder();
            String sep = String.valueOf(separator);
            
            if (hasTextMonth) {
                // Text month formats
                if (yearPos == 2) { // DD-MMM-YYYY
                    pattern.append(lengths[0] == 1 ? "d" : "dd").append(sep)
                           .append("MMM").append(sep)
                           .append(lengths[2] == 2 ? "yy" : "yyyy");
                } else if (yearPos == 0) { // YYYY-MMM-DD
                    pattern.append(lengths[0] == 2 ? "yy" : "yyyy").append(sep)
                           .append("MMM").append(sep)
                           .append(lengths[2] == 1 ? "d" : "dd");
                }
            } else {
                // Numeric formats
                if (yearPos == 0) { // YYYY-MM-DD (ISO format)
                    pattern.append(lengths[0] == 2 ? "yy" : "yyyy").append(sep)
                           .append(lengths[1] == 1 ? "M" : "MM").append(sep)
                           .append(lengths[2] == 1 ? "d" : "dd");
                } else if (yearPos == 2) { // DD/MM/YYYY or MM/DD/YYYY
                    // Default to DD/MM/YYYY for Indian format
                    pattern.append(lengths[0] == 1 ? "d" : "dd").append(sep)
                           .append(lengths[1] == 1 ? "M" : "MM").append(sep)
                           .append(lengths[2] == 2 ? "yy" : "yyyy");
                }
            }
            
            if (pattern.length() > 0) {
                System.out.println("Detected date format pattern: " + pattern.toString() + " for date: " + dateStr);
                return DateTimeFormatter.ofPattern(pattern.toString());
            }
        } catch (Exception e) {
            System.out.println("Failed to detect date format for: " + dateStr + " - " + e.getMessage());
        }
        
        return null;
    }
    
    /**
     * Analyze sample values and detect the most likely date format
     * Tests multiple samples against all available formatters
     * 
     * @param sampleValues List of sample date strings from the Excel column
     * @return DateFormatAnalysis with detected format and confidence
     */
    private DateFormatAnalysis analyzeAndDetectDateFormat(List<String> sampleValues) {
        if (sampleValues == null || sampleValues.isEmpty()) {
            return new DateFormatAnalysis(null, 0.0, "No sample values provided");
        }

        // Filter out empty/null values and increase sample size for better reliability
        List<String> validSamples = sampleValues.stream()
                .filter(value -> value != null && !value.trim().isEmpty())
                .filter(value -> looksLikeDate(value.trim())) // Pre-filter obvious non-dates
                .limit(15) // Increased from 10 to 15 for better statistical reliability
                .collect(java.util.stream.Collectors.toList());

        if (validSamples.isEmpty()) {
            return new DateFormatAnalysis(null, 0.0, "No valid date-like sample values found");
        }

        System.out.println("🔍 ANALYZING " + validSamples.size() + " valid date samples: " + validSamples);
        
        // Track success count for each formatter
        Map<String, Integer> formatSuccessCount = new HashMap<>();
        
        // Test each formatter against all sample values
        for (Map.Entry<String, DateTimeFormatter> entry : COMMON_DATE_FORMATTERS.entrySet()) {
            String pattern = entry.getKey();
            DateTimeFormatter formatter = entry.getValue();
            int successCount = 0;
            
            for (String sample : validSamples) {
                try {
                    // Try parsing as datetime first (for PDF formats), then as date (for Excel formats)
                    if (pattern.contains("HH:mm") || pattern.contains("H:mm")) {
                        // DateTime format - use LocalDateTime.parse
                        LocalDateTime.parse(sample.trim(), formatter);
                    } else {
                        // Date-only format - use LocalDate.parse
                        LocalDate.parse(sample.trim(), formatter);
                    }
                    successCount++;
                } catch (DateTimeParseException ignored) {
                    // Continue testing other formats
                }
            }
            
            if (successCount > 0) {
                formatSuccessCount.put(pattern, successCount);
                System.out.println("✅ Format '" + pattern + "' successfully parsed " + successCount + "/" + validSamples.size() + " samples");
            } else {
                System.out.println("❌ Format '" + pattern + "' failed to parse any samples");
            }
        }
        
        // Find the format with highest success rate
        if (formatSuccessCount.isEmpty()) {
            return new DateFormatAnalysis(null, 0.0, "No formats could parse the sample values");
        }
        
        // Get the best format
        String bestFormat = formatSuccessCount.entrySet().stream()
                .max(Map.Entry.<String, Integer>comparingByValue()
                        .thenComparing(entry -> entry.getKey().length())) // Prefer more specific formats
                .map(Map.Entry::getKey)
                .orElse(null);

        if (bestFormat != null) {
            int successCount = formatSuccessCount.get(bestFormat);
            double rawConfidence = (double) successCount / validSamples.size();

            // ENHANCED CONFIDENCE CALCULATION for date format detection
            double enhancedConfidence = rawConfidence;

            // Boost confidence if we have good sample coverage
            if (successCount >= 2 && validSamples.size() >= 2) {
                // If majority of samples parse successfully, boost confidence
                if (rawConfidence >= 0.6) {
                    enhancedConfidence = Math.min(0.95, rawConfidence + 0.2); // Cap at 95%
                } else if (rawConfidence >= 0.4 && successCount >= 2) {
                    enhancedConfidence = Math.min(0.80, rawConfidence + 0.15);
                }
            }

            String reason = String.format("Successfully parsed %d/%d samples with format '%s' (raw: %.0f%%, enhanced: %.0f%%)",
                                        successCount, validSamples.size(), bestFormat, rawConfidence * 100, enhancedConfidence * 100);

            System.out.println("✅ Detected date format: '" + bestFormat + "' with enhanced confidence: " + String.format("%.0f", enhancedConfidence * 100) + "% (" + reason + ")");

            return new DateFormatAnalysis(bestFormat, enhancedConfidence, reason);
        }

        return new DateFormatAnalysis(null, 0.0, "Failed to detect consistent date format");
    }

    /**
     * Quick check if a string looks like a date or datetime (contains typical date patterns)
     */
    private boolean looksLikeDate(String value) {
        if (value == null || value.length() < 6) return false;

        // Check for common date patterns: numbers separated by common delimiters
        return value.matches(".*\\d+[/\\-\\.]\\d+[/\\-\\.]\\d+.*") || // dd/mm/yyyy, dd-mm-yyyy, dd.mm.yyyy
               value.matches(".*\\d{4}[/\\-\\.]\\d{1,2}[/\\-\\.]\\d{1,2}.*") || // yyyy/mm/dd formats
               value.matches(".*\\d{1,2}[/\\-\\.]\\w{3}[/\\-\\.]\\d{2,4}.*") || // dd/MMM/yyyy formats
               value.matches(".*\\d+[/\\-\\.]\\d+[/\\-\\.]\\d+\\s+\\d+:\\d+.*"); // datetime patterns: dd/mm/yyyy hh:mm
    }
    
    /**
     * Internal class to hold date format analysis results
     */
    private static class DateFormatAnalysis {
        final String detectedFormat;
        final double confidence;
        final String reason;
        
        DateFormatAnalysis(String detectedFormat, double confidence, String reason) {
            this.detectedFormat = detectedFormat;
            this.confidence = confidence;
            this.reason = reason;
        }
    }
    
    private BigDecimal parseAmount(Row row, Integer columnIndex) {
        if (columnIndex == null || columnIndex < 0) return null;

        Cell cell = row.getCell(columnIndex);
        if (cell == null) return null;

        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue());
        }

        String cellValue = getCellValueAsString(cell);
        if (cellValue == null || cellValue.trim().isEmpty()) return null;

        // Clean the amount string - remove currency symbols, commas, extra spaces
        String originalValue = cellValue.trim();
        cellValue = cellValue.trim()
                           .replaceAll("[₹$€£,\\s]", "") // Remove currency symbols and commas
                           .replaceAll("\\(([0-9.]+)\\)", "-$1"); // Handle negative amounts in parentheses

        try {
            return new BigDecimal(cellValue);
        } catch (NumberFormatException e) {
            System.out.println("Unable to parse amount: " + cellValue + " from cell: " + originalValue);
            return null;
        }
    }

    /**
     * Enhanced amount parsing that can handle amounts with Cr/Dr suffixes
     * Returns a ParsedAmount object containing both the amount and type indicator
     */
    private ParsedAmount parseAmountWithType(Row row, Integer columnIndex) {
        if (columnIndex == null || columnIndex < 0) return null;

        Cell cell = row.getCell(columnIndex);
        if (cell == null) return null;

        String cellValue = getCellValueAsString(cell);
        if (cellValue == null || cellValue.trim().isEmpty()) return null;

        String originalValue = cellValue.trim();
        System.out.println("🔍 Parsing amount with type from: '" + originalValue + "'");

        // Check for Credit/Debit indicators in the amount string
        boolean isCredit = false;
        boolean isDebit = false;

        String cleanValue = originalValue.toLowerCase();

        // Detect Credit indicators
        if (cleanValue.endsWith(" cr") || cleanValue.endsWith(" credit") ||
            cleanValue.endsWith("cr") || cleanValue.contains("credit")) {
            isCredit = true;
            // Remove the credit indicator from the amount
            originalValue = originalValue.replaceAll("(?i)\\s*(cr|credit)\\s*$", "").trim();
        }
        // Detect Debit indicators
        else if (cleanValue.endsWith(" dr") || cleanValue.endsWith(" debit") ||
                 cleanValue.endsWith("dr") || cleanValue.contains("debit")) {
            isDebit = true;
            // Remove the debit indicator from the amount
            originalValue = originalValue.replaceAll("(?i)\\s*(dr|debit)\\s*$", "").trim();
        }

        // Clean the amount string - remove currency symbols, commas, extra spaces
        String amountStr = originalValue
                .replaceAll("[₹$€£,\\s]", "") // Remove currency symbols and commas
                .replaceAll("\\(([0-9.]+)\\)", "-$1"); // Handle negative amounts in parentheses

        try {
            BigDecimal amount = new BigDecimal(amountStr);

            // If amount is negative, it's a debit regardless of suffix
            if (amount.compareTo(BigDecimal.ZERO) < 0) {
                amount = amount.abs(); // Convert to positive
                isDebit = true;
                isCredit = false;
            }

            String typeIndicator = isCredit ? "CREDIT" : isDebit ? "DEBIT" : "UNKNOWN";
            System.out.println("✅ Parsed: " + amount + " as " + typeIndicator + " from '" + cellValue + "'");

            return new ParsedAmount(amount, isCredit, isDebit);

        } catch (NumberFormatException e) {
            System.out.println("❌ Unable to parse amount: " + amountStr + " from cell: " + originalValue);
            return null;
        }
    }

    /**
     * Inner class to hold parsed amount with type information
     */
    private static class ParsedAmount {
        final BigDecimal amount;
        final boolean isCredit;
        final boolean isDebit;

        ParsedAmount(BigDecimal amount, boolean isCredit, boolean isDebit) {
            this.amount = amount;
            this.isCredit = isCredit;
            this.isDebit = isDebit;
        }
    }
    
    private Map<String, ExcelPreviewDTO.FieldSuggestion> generateFieldSuggestions(
            List<List<String>> previewRows, int headerRowIndex) {

        Map<String, ExcelPreviewDTO.FieldSuggestion> suggestions = new HashMap<>();

        if (previewRows.isEmpty() || headerRowIndex >= previewRows.size()) {
            System.out.println("No preview rows available or invalid header row index");
            return suggestions;
        }

        List<String> headers = previewRows.get(headerRowIndex);
        System.out.println("Generating field suggestions for " + headers.size() + " columns from header row " + headerRowIndex + ": " + headers);

        // Track used column indices to prevent conflicts
        Set<Integer> usedColumnIndices = new HashSet<>();

        for (int colIndex = 0; colIndex < headers.size(); colIndex++) {
            String header = headers.get(colIndex);
            if (header == null || header.trim().isEmpty()) {
                System.out.println("Skipping empty header at column " + colIndex);
                continue;
            }

            String headerLower = header.toLowerCase().trim();
            System.out.println("Analyzing column " + colIndex + ": '" + headerLower + "' (original: '" + header + "')");

            // Get sample values from this column
            List<String> sampleValues = getSampleValues(previewRows, colIndex, headerRowIndex + 1);

            // Suggest field mapping based on header content
            ExcelPreviewDTO.FieldSuggestion suggestion = suggestFieldMapping(headerLower, sampleValues, colIndex);

            if (suggestion != null && !usedColumnIndices.contains(suggestion.getColumnIndex())) {
                System.out.println("✅ Created suggestion: " + suggestion.getFieldName() + " -> column " + colIndex + " (confidence: " + suggestion.getConfidence() + "%)");
                suggestions.put(suggestion.getFieldName(), suggestion);
                usedColumnIndices.add(suggestion.getColumnIndex());
            } else if (suggestion != null) {
                System.out.println("⚠️ Skipped duplicate column mapping for " + suggestion.getFieldName() + " -> column " + colIndex);
            } else {
                System.out.println("❌ No field mapping suggestion for column " + colIndex + ": '" + header + "'");
            }
        }

        System.out.println("📊 Field suggestion summary: " + suggestions.size() + " suggestions for " + headers.size() + " columns");
        return suggestions;
    }
    
    private ExcelPreviewDTO.FieldSuggestion suggestFieldMapping(String header, List<String> sampleValues, int columnIndex) {
        System.out.println("🔍 CHECKING field mapping for header: '" + header + "' with sample values: " + sampleValues);
        
        // Date field patterns
        if (header.contains("date") || header.contains("tarikh")) {
            System.out.println("Header '" + header + "' contains date pattern");
            System.out.println("Header '" + header + "' identified as transaction date");
            return createSuggestion("transactionDate", columnIndex, 0.95, 
                "Header contains 'date'", sampleValues);
        }
        
        // Description/Narration patterns
        if (header.contains("description") || header.contains("narration") || 
            header.contains("particulars") || header.contains("details") ||
            header.contains("remarks") || header.contains("remark") ||
            (header.contains("transaction") && !header.contains("amount") && !header.contains("date"))) {
            System.out.println("Header '" + header + "' identified as description/narration");
            return createSuggestion("description", columnIndex, 0.9, 
                "Header suggests transaction description", sampleValues);
        }
        
        // Amount field patterns
        if (header.contains("debit") || header.contains("withdrawal") || header.contains("dr")) {
            System.out.println("Header '" + header + "' identified as debit amount");
            return createSuggestion("debitAmount", columnIndex, 0.95, 
                "Header suggests debit amount", sampleValues);
        }
        
        if (header.contains("credit") || header.contains("deposit") || header.contains("cr")) {
            System.out.println("Header '" + header + "' identified as credit amount");
            return createSuggestion("creditAmount", columnIndex, 0.95, 
                "Header suggests credit amount", sampleValues);
        }
        
        // Special handling for Neo Coins format - exclude "neu coins" from amount mapping
        if (header.contains("amount") && !header.contains("balance") && 
            !header.contains("neu") && !header.contains("coins")) {
            // For PDFs and unified amount columns, suggest 'amount' instead of specific debit/credit
            System.out.println("Header '" + header + "' identified as unified amount column");
            return createSuggestion("amount", columnIndex, 0.8, 
                "Header suggests unified amount column", sampleValues);
        }
        
        // Specific check for "Amount(in Rs.)" or similar patterns to ensure it gets mapped correctly
        if (header.contains("amount") && header.contains("rs") && !header.contains("neu") && !header.contains("coins")) {
            System.out.println("Header '" + header + "' identified as currency amount column");
            return createSuggestion("amount", columnIndex, 0.95, 
                "Header contains amount with currency indicator", sampleValues);
        }
        
        // Transaction Type field patterns - exclude Neo Coins format columns
        if ((header.contains("type") || header.contains("cr/dr") || header.contains("credit/debit") ||
            header.equals("cr") || header.equals("dr") || header.contains("transaction type") ||
            header.contains("dr/cr") || header.contains("debit/credit") || header.contains("indicator")) &&
            !header.contains("neu") && !header.contains("coins") && !header.contains("description")) {
            System.out.println("Header '" + header + "' identified as transaction type indicator");
            return createSuggestion("transactionType", columnIndex, 0.9, 
                "Header suggests transaction type indicator", sampleValues);
        }
        
        // Reference field patterns
        if (header.contains("reference") || header.contains("ref") || 
            header.contains("cheque") || header.contains("check")) {
            return createSuggestion("referenceNumber", columnIndex, 0.8, 
                "Header suggests reference number", sampleValues);
        }
        
        // Remarks field patterns
        if (header.contains("remarks") || header.contains("notes") || header.contains("memo")) {
            return createSuggestion("remarks", columnIndex, 0.8, 
                "Header suggests remarks", sampleValues);
        }
        
        return null;
    }
    
    private double calculateFieldConfidence(String header, Set<String> patterns, List<String> sampleValues, String fieldName) {
        double confidence = 0.0;
        
        // Direct pattern matching
        for (String pattern : patterns) {
            if (header.equals(pattern)) {
                confidence = Math.max(confidence, 0.95); // Exact match
            } else if (header.contains(pattern)) {
                confidence = Math.max(confidence, 0.8); // Contains pattern
            } else if (pattern.contains(header) && header.length() > 2) {
                confidence = Math.max(confidence, 0.6); // Partial match
            }
        }
        
        // Sample value analysis for additional confidence
        if (confidence > 0 && !sampleValues.isEmpty()) {
            confidence += analyzeSampleValues(sampleValues, fieldName) * 0.2;
            confidence = Math.min(confidence, 1.0); // Cap at 100%
        }
        
        return confidence;
    }
    
    private double analyzeSampleValues(List<String> sampleValues, String fieldName) {
        if (sampleValues.isEmpty()) return 0.0;
        
        switch (fieldName) {
            case "transactionDate":
                return analyzeDateSamples(sampleValues);
            case "debitAmount":
                return analyzeAmountType(sampleValues, true);
            case "creditAmount":
                return analyzeAmountType(sampleValues, false);
            case "referenceNumber":
                return analyzeReferenceSamples(sampleValues);
            case "description":
                return analyzeDescriptionSamples(sampleValues);
            default:
                return 0.0;
        }
    }
    
    private double analyzeDateSamples(List<String> samples) {
        int dateCount = 0;
        for (String sample : samples) {
            if (sample == null || sample.trim().isEmpty()) continue;
            if (isLikelyDate(sample.trim())) {
                dateCount++;
            }
        }
        return samples.isEmpty() ? 0.0 : (double) dateCount / samples.size();
    }
    
    private boolean isLikelyDate(String value) {
        // Check if value matches common date patterns
        return Pattern.matches("\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}", value) ||
               Pattern.matches("\\d{4}[/\\-.]\\d{1,2}[/\\-.]\\d{1,2}", value) ||
               Pattern.matches("\\d{1,2}[/\\-.]\\w{3}[/\\-.]\\d{2,4}", value);
    }
    
    private double analyzeAmountType(List<String> samples, boolean isDebit) {
        int matchCount = 0;
        for (String sample : samples) {
            if (sample == null || sample.trim().isEmpty()) continue;
            
            String cleaned = sample.trim().replaceAll("[₹$€£,\\s]", "");
            boolean hasNegative = cleaned.startsWith("-") || cleaned.matches("\\(.*\\)");
            boolean hasPositive = !hasNegative && Pattern.matches(".*\\d+.*", cleaned);
            
            if (isDebit && hasNegative) matchCount++;
            if (!isDebit && hasPositive) matchCount++;
        }
        return samples.isEmpty() ? 0.0 : (double) matchCount / samples.size();
    }
    
    
    private double analyzeReferenceSamples(List<String> samples) {
        // Reference numbers are typically alphanumeric
        int refCount = 0;
        for (String sample : samples) {
            if (sample == null || sample.trim().isEmpty()) continue;
            if (Pattern.matches("[A-Za-z0-9]+", sample.replaceAll("[\\s\\-]", ""))) {
                refCount++;
            }
        }
        return samples.isEmpty() ? 0.0 : (double) refCount / samples.size();
    }
    
    private double analyzeDescriptionSamples(List<String> samples) {
        // Descriptions typically have mixed text content
        int textCount = 0;
        for (String sample : samples) {
            if (sample == null || sample.trim().isEmpty()) continue;
            if (sample.length() > 5 && Pattern.matches(".*[a-zA-Z].*", sample)) {
                textCount++;
            }
        }
        return samples.isEmpty() ? 0.0 : (double) textCount / samples.size();
    }
    
    private ExcelPreviewDTO.FieldSuggestion createSuggestion(String fieldName, int columnIndex,
                                                           double confidence, String reason, List<String> sampleValues) {

        ExcelPreviewDTO.FieldSuggestion.FieldSuggestionBuilder builder = ExcelPreviewDTO.FieldSuggestion.builder()
            .fieldName(fieldName)
            .columnIndex(columnIndex)
            .confidence(confidence)
            .reason(reason)
            .sampleValues(sampleValues);

        // For date fields, automatically detect the date format and apply intelligent confidence boosting
        if (fieldName.contains("Date") && sampleValues != null && !sampleValues.isEmpty()) {
            System.out.println("🔍 DETECTING date format for field '" + fieldName + "' with " + sampleValues.size() + " sample values: " + sampleValues);

            DateFormatAnalysis analysis = analyzeAndDetectDateFormat(sampleValues);

            // INTELLIGENT CONFIDENCE BOOSTING FOR DATE FIELDS
            double finalConfidence = confidence; // Start with field detection confidence (usually 95%)

            if (analysis.detectedFormat != null) {
                builder.detectedDateFormat(analysis.detectedFormat)
                       .formatConfidence(analysis.confidence)
                       .formatReason(analysis.reason);

                // If format detection succeeds, ensure minimum confidence based on field + format success
                if (analysis.confidence >= 0.5) { // Format detected successfully on majority of samples
                    finalConfidence = Math.max(confidence, 0.90); // Ensure at least 90% confidence
                    System.out.println("✅ Date format detected successfully - boosted confidence to " + String.format("%.0f", finalConfidence * 100) + "%");
                }

                System.out.println("Auto-detected date format for '" + fieldName + "': '" + analysis.detectedFormat + "' (format confidence: " + String.format("%.0f", analysis.confidence * 100) + "%)");
            } else {
                // Even if format detection fails, if header clearly indicates date, maintain high confidence
                if (confidence >= 0.90) { // Clear date header like "Date", "Transaction Date"
                    finalConfidence = 0.85; // Slightly reduce but keep high confidence
                    System.out.println("⚠️ Format detection failed but clear date header - maintaining " + String.format("%.0f", finalConfidence * 100) + "% confidence");
                }

                // Fallback to default Indian format
                builder.detectedDateFormat("dd/MM/yyyy")
                       .formatConfidence(0.3)
                       .formatReason("Fallback to default Indian format - " + analysis.reason);

                System.out.println("Could not detect date format for '" + fieldName + "', using fallback 'dd/MM/yyyy': " + analysis.reason);
            }

            // Update the confidence with the boosted value
            builder.confidence(finalConfidence);

            System.out.println("📊 FINAL date field confidence: " + String.format("%.0f", finalConfidence * 100) + "% (was " + String.format("%.0f", confidence * 100) + "%)");
        }

        return builder.build();
    }
    
    private List<String> getSampleValues(List<List<String>> previewRows, int columnIndex, int startRow) {
        List<String> samples = new ArrayList<>();

        // Increased sample collection from 3 to 8 rows for better reliability
        int maxSamples = 8;
        int rowsToCheck = Math.min(previewRows.size(), startRow + maxSamples);

        for (int i = startRow; i < rowsToCheck; i++) {
            if (i < previewRows.size()) {
                List<String> row = previewRows.get(i);
                if (columnIndex < row.size()) {
                    String value = row.get(columnIndex);
                    if (value != null && !value.trim().isEmpty()) {
                        samples.add(value.trim());
                    }
                }
            }
        }

        System.out.println("🔍 Collected " + samples.size() + " sample values for column " + columnIndex + " (checked " + (rowsToCheck - startRow) + " rows)");
        return samples;
    }
    
    private boolean isLikelyHeaderRow(List<String> rowData) {
        if (rowData == null || rowData.isEmpty()) return false;
        
        int headerTermCount = 0;
        int totalTerms = 0;
        
        // Enhanced header detection using all field patterns
        Set<String> allHeaderTerms = new HashSet<>();
        for (Set<String> patterns : ENHANCED_FIELD_PATTERNS.values()) {
            allHeaderTerms.addAll(patterns);
        }
        
        for (String cell : rowData) {
            if (cell == null || cell.trim().isEmpty()) continue;
            totalTerms++;
            
            String cellLower = cell.toLowerCase().trim();
            
            // Check for exact matches first
            if (allHeaderTerms.contains(cellLower)) {
                headerTermCount += 2; // Give more weight to exact matches
                continue;
            }
            
            // Check for partial matches
            for (String term : allHeaderTerms) {
                if (cellLower.contains(term) || term.contains(cellLower)) {
                    headerTermCount++;
                    break;
                }
            }
        }
        
        // Improved threshold: require at least 30% match and minimum 2 terms
        return headerTermCount >= Math.max(2, totalTerms * 0.3);
    }
    
    private List<String> extractRowData(Row row) {
        List<String> rowData = new ArrayList<>();
        if (row == null) return rowData;
        
        for (int i = 0; i < row.getLastCellNum(); i++) {
            Cell cell = row.getCell(i);
            rowData.add(getCellValueAsString(cell));
        }
        
        return rowData;
    }
    
    private boolean isEmptyRow(Row row) {
        if (row == null) return true;
        
        for (int i = 0; i < row.getLastCellNum(); i++) {
            Cell cell = row.getCell(i);
            String cellValue = getCellValueAsString(cell);
            if (cellValue != null && !cellValue.trim().isEmpty()) {
                return false;
            }
        }
        
        return true;
    }
    
    private String getCellValueAsString(Cell cell) {
        if (cell == null) return null;
        
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                return String.valueOf(cell.getNumericCellValue());
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                return cell.getCellFormula();
            default:
                return null;
        }
    }
    
    /**
     * Validates if a row contains a valid transaction date in the specified column
     * @param row The Excel row to check
     * @param dateColumnIndex The column index containing the date
     * @param dateFormat The expected date format (can be null)
     * @return true if the row has a valid parseable date
     */
    private boolean hasValidTransactionDate(Row row, int dateColumnIndex, String dateFormat) {
        if (row == null || dateColumnIndex < 0) {
            return false;
        }
        
        Cell dateCell = row.getCell(dateColumnIndex);
        if (dateCell == null) {
            return false;
        }
        
        // Try to parse the date using existing parseDate logic
        LocalDate parsedDate = parseDate(row, dateColumnIndex, dateFormat);
        boolean isValid = parsedDate != null;
        
        if (isValid) {
            System.out.println("Row " + row.getRowNum() + " has valid transaction date: " + parsedDate);
        } else {
            System.out.println("Row " + row.getRowNum() + " has invalid transaction date in column " + dateColumnIndex);
        }
        
        return isValid;
    }
    
    /**
     * Finds the first row after the header that contains valid transaction data
     * Uses the transaction date column to identify where actual data begins
     * @param sheet The Excel sheet
     * @param headerRowIndex The row index of the header (selected by user)
     * @param mapping The column mapping configuration
     * @return The row index where data parsing should start
     */
    private int findFirstDataRowAfterHeader(Sheet sheet, int headerRowIndex, ColumnMappingDTO mapping) {
        Integer dateColumnIndex = mapping.getFieldMappings().get("transactionDate");
        
        if (dateColumnIndex == null) {
            System.out.println("No transaction date column mapping found, using default offset from header");
            return headerRowIndex + 1;
        }
        
        String dateFormat = mapping.getDateFormat("transactionDate");
        System.out.println("🔍 Scanning for data start after header row " + headerRowIndex + " using date column " + dateColumnIndex + " with format '" + dateFormat + "'");
        
        // Start scanning from the row after header
        for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null || isEmptyRow(row)) {
                System.out.println("Skipping empty row " + rowIndex);
                continue;
            }
            
            // Check if this row has a valid transaction date
            if (hasValidTransactionDate(row, dateColumnIndex, dateFormat)) {
                System.out.println("✅ Found data start at row " + rowIndex + " (first valid transaction date after header row " + headerRowIndex + ")");
                return rowIndex;
            } else {
                System.out.println("Row " + rowIndex + " skipped - no valid transaction date (might be summary/formatting row)");
            }
        }
        
        // Fallback to header + 1 if no valid date found
        System.out.println("⚠️ No valid transaction date found after header row " + headerRowIndex + ", falling back to header + 1");
        return headerRowIndex + 1;
    }
    
    private Workbook createWorkbook(InputStream inputStream, String fileName) throws IOException {
        if (fileName != null && fileName.toLowerCase().endsWith(".xlsx")) {
            return new XSSFWorkbook(inputStream);
        } else {
            return new HSSFWorkbook(inputStream);
        }
    }
    
    /**
     * Find the preferred column mapping for the given account using smart fallback logic.
     * Priority order:
     * 1. Account's default column mapping (if set)
     * 2. User's matching saved template (by bank name/pattern)
     * 3. System-wide template matching (HDFC/ICICI presets)
     * 4. Return null to trigger auto-detection
     */
    private ColumnMappingDTO findPreferredColumnMapping(Long accountId) {
        if (accountId == null) {
            System.out.println("No account ID provided, skipping column mapping lookup");
            return null;
        }

        try {
            // Check for direct account-specific column mapping
            Optional<ColumnMappingDTO> accountMapping = columnMappingService.getColumnMappingForAccount(accountId);
            if (accountMapping.isPresent()) {
                System.out.println("Found account-specific column mapping: " + accountMapping.get().getTemplateName());
                return accountMapping.get();
            }

            // No account-specific mapping found, use auto-detection
            System.out.println("No account-specific mapping found, using auto-detection");

        } catch (Exception e) {
            System.out.println("Error looking up column mapping for account " + accountId + ": " + e.getMessage());
        }

        // Return null to trigger auto-detection
        return null;
    }

    /**
     * Detects and expands single columns containing delimited data into multiple columns
     * Handles common delimiters: comma, semicolon, pipe, tab
     */
    private List<List<String>> expandDelimitedColumns(List<List<String>> previewRows) {
        System.out.println("🔍 DELIMITER ANALYSIS: Starting with " + previewRows.size() + " preview rows");

        if (previewRows.isEmpty()) {
            System.out.println("❌ No preview rows to analyze");
            return previewRows;
        }

        // Debug: Show current row structure
        System.out.println("🔍 Current row sizes: " + previewRows.stream().limit(5).map(row -> String.valueOf(row.size())).collect(Collectors.joining(", ")));

        // Check if we have only one column that might contain delimited data
        boolean hasSingleColumn = previewRows.stream().allMatch(row -> row.size() <= 1);
        System.out.println("🔍 Single column check: " + hasSingleColumn);

        if (!hasSingleColumn) {
            System.out.println("✅ Multiple columns already detected (" + previewRows.get(0).size() + " columns), no expansion needed");
            return previewRows; // Already multiple columns, no need to expand
        }

        System.out.println("🔍 Single column detected, checking for delimited data...");

        // Show sample data from first column
        System.out.println("🔍 Sample single column data:");
        for (int i = 0; i < Math.min(3, previewRows.size()); i++) {
            String cellContent = previewRows.get(i).isEmpty() ? "[empty]" : previewRows.get(i).get(0);
            System.out.println("   Row " + i + ": '" + cellContent + "' (length: " + (cellContent != null ? cellContent.length() : 0) + ")");
        }

        // Common delimiters to check
        String[] delimiters = {",", ";", "|", "\t", "~"};

        // Analyze first few non-empty rows to find the best delimiter
        String bestDelimiter = null;
        int maxSplitCount = 1;

        for (String delimiter : delimiters) {
            int splitCount = analyzeDelimiter(previewRows, delimiter);
            System.out.println("🔍 Delimiter '" + delimiter + "' analysis: " + splitCount + " average splits");
            if (splitCount > maxSplitCount && splitCount >= 3) { // Need at least 3 fields for transaction data
                maxSplitCount = splitCount;
                bestDelimiter = delimiter;
            }
        }

        if (bestDelimiter != null) {
            System.out.println("✅ Best delimiter found: '" + bestDelimiter + "' with " + maxSplitCount + " fields");
            List<List<String>> expandedRows = expandRowsByDelimiter(previewRows, bestDelimiter);
            System.out.println("✅ Expansion complete: " + expandedRows.get(0).size() + " columns after splitting");
            return expandedRows;
        } else {
            System.out.println("❌ No suitable delimiter found, keeping single column structure");
            return previewRows;
        }
    }

    /**
     * Analyzes how many fields a delimiter would create on average
     */
    private int analyzeDelimiter(List<List<String>> previewRows, String delimiter) {
        int totalSplits = 0;
        int validRows = 0;

        for (List<String> row : previewRows) {
            if (row.isEmpty() || row.get(0) == null || row.get(0).trim().isEmpty()) {
                continue;
            }

            String[] splits = row.get(0).split(Pattern.quote(delimiter));
            if (splits.length > 1) {
                totalSplits += splits.length;
                validRows++;
            }
        }

        return validRows > 0 ? totalSplits / validRows : 1;
    }

    /**
     * Expands rows by splitting the first column using the specified delimiter
     */
    private List<List<String>> expandRowsByDelimiter(List<List<String>> previewRows, String delimiter) {
        List<List<String>> expandedRows = new ArrayList<>();

        for (List<String> row : previewRows) {
            List<String> expandedRow = new ArrayList<>();

            if (row.isEmpty() || row.get(0) == null) {
                expandedRow.add(""); // Keep empty row structure
            } else {
                String[] splits = row.get(0).split(Pattern.quote(delimiter));
                for (String split : splits) {
                    expandedRow.add(split.trim());
                }
            }

            expandedRows.add(expandedRow);
        }

        return expandedRows;
    }

    /**
     * Convert ColumnMappingDTO to JSON string for template processing
     * Only includes the fields needed for preview generation
     */
    private String convertColumnMappingToJson(ColumnMappingDTO mapping) {
        try {
            // Create a simplified template data object with only the essential fields
            Map<String, Object> templateData = new HashMap<>();
            templateData.put("templateName", mapping.getTemplateName());
            templateData.put("fieldMappings", mapping.getFieldMappings());
            templateData.put("dateFormats", mapping.getDateFormats());
            templateData.put("headerRowIndex", mapping.getHeaderRowIndex() != null ? mapping.getHeaderRowIndex() : 0);
            templateData.put("dataStartRowIndex", mapping.getDataStartRowIndex() != null ? mapping.getDataStartRowIndex() : 1);
            
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.writeValueAsString(templateData);
        } catch (Exception e) {
            System.out.println("Error converting column mapping to JSON: " + e.getMessage());
            return "{}";
        }
    }

    /**
     * Extract time from transaction description
     * Looks for patterns like "18:43:51 UPI-Zepto", "10:39:03 UPI-Vendify"
     */
    private LocalTime extractTimeFromDescription(String description) {
        if (description == null || description.trim().isEmpty()) {
            return null;
        }

        String trimmedDesc = description.trim();
        
        // Pattern to match time in HH:mm:ss format at the beginning of description
        // Now supports both "HH:mm:ss" (standalone) and "HH:mm:ss " (with space)
        Pattern timePattern = Pattern.compile("^(\\d{1,2}):(\\d{2}):(\\d{2})(?:\\s|$)");
        Matcher matcher = timePattern.matcher(trimmedDesc);

        if (matcher.find()) {
            try {
                int hour = Integer.parseInt(matcher.group(1));
                int minute = Integer.parseInt(matcher.group(2));
                int second = Integer.parseInt(matcher.group(3));

                // Validate time components
                if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59 && second >= 0 && second <= 59) {
                    
                    // Check if the description is ONLY a timestamp (no actual transaction info)
                    String afterTime = trimmedDesc.substring(matcher.end()).trim();
                    if (afterTime.isEmpty()) {
                        // Description contains only timestamp - don't extract time, let removal handle it
                        System.out.println("Description contains only timestamp: " + trimmedDesc + ", not extracting time");
                        return null;
                    }
                    
                    return LocalTime.of(hour, minute, second);
                }
            } catch (NumberFormatException | DateTimeParseException e) {
                System.out.println("Failed to parse time from: " + matcher.group(0));
            }
        }

        return null;
    }

    /**
     * Remove time from transaction description to clean it up
     */
    private String removeTimeFromDescription(String description) {
        if (description == null || description.trim().isEmpty()) {
            return description;
        }

        String trimmedDesc = description.trim();
        
        // Check if description is ONLY a timestamp pattern (like "13:57:48")
        Pattern pureTimestampPattern = Pattern.compile("^\\d{1,2}:\\d{2}:\\d{2}$");
        if (pureTimestampPattern.matcher(trimmedDesc).matches()) {
            System.out.println("Removing pure timestamp description: " + trimmedDesc);
            return ""; // Return empty string for pure timestamps
        }
        
        // Remove time pattern from the beginning of description (handles both with and without trailing spaces)
        Pattern timePattern = Pattern.compile("^\\d{1,2}:\\d{2}:\\d{2}\\s*");
        return timePattern.matcher(trimmedDesc).replaceFirst("").trim();
    }
}