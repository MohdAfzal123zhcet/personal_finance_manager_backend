package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.TransactionDTO;
import com.personal.personalfinance.dto.PDFPreviewDTO;
import com.personal.personalfinance.dto.ColumnMappingDTO;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PDFParserService {

    private final OllamaVisionParserService ollamaVisionParserService;

    // Optimized and cached regex patterns for better performance
    private static final class PatternCache {
        // Enhanced pattern for HDFC Credit Card format: DD/MM/YYYY HH:MM:SS DESCRIPTION [BASE_NEUCOINS] AMOUNT [CR]
        static final Pattern HDFC_CREDIT_CARD = Pattern.compile(
            "(\\d{2}[/-]\\d{2}[/-]\\d{2,4})\\s+(\\d{2}:\\d{2}:\\d{2})\\s+(.+?)\\s+(?:(\\d+)\\s+)?(\\d+(?:\\.\\d{2})|\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?)\\s*(Cr|Dr|CR|DR)?",
            Pattern.CASE_INSENSITIVE
        );

        // Enhanced pattern to handle HDFC Credit Card format with time: DD/MM/YYYY HH:MM:SS DESCRIPTION AMOUNT
        static final Pattern TRANSACTION_WITH_TIME = Pattern.compile(
            "(\\d{2}[/-]\\d{2}[/-]\\d{2,4})\\s+(\\d{2}:\\d{2}:\\d{2})\\s+(.+?)\\s+(\\d+(?:\\.\\d{2})|\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?)\\s*(Cr|Dr)?",
            Pattern.CASE_INSENSITIVE
        );

        // Fallback pattern for other formats without time: DD/MM/YYYY DESCRIPTION AMOUNT
        static final Pattern TRANSACTION_BASIC = Pattern.compile(
            "(\\d{2}[/-]\\d{2}[/-]\\d{2,4})\\s+(.+?)\\s+(\\d+(?:\\.\\d{2})|\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?)\\s*(Cr|Dr)?",
            Pattern.CASE_INSENSITIVE
        );

        // Neo Coins specific pattern: DATE TRANSACTION_DESCRIPTION BASE_NEU_COINS AMOUNT(Rs.)
        static final Pattern NEO_COINS_BASIC = Pattern.compile(
            "(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\s+(.+?)\\s+(\\d+(?:\\.\\d{2})?)\\s+(\\d+(?:\\.\\d{2}|,\\d{3})*(?:\\.\\d{2})?)\\s*(?:Rs\\.?)?",
            Pattern.CASE_INSENSITIVE
        );

        // Enhanced Neo Coins pattern with more flexibility
        static final Pattern NEO_COINS_ENHANCED = Pattern.compile(
            "(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\s+(.+?)\\s+(?:Base\\s+neu\\s+Coins[:\\s*]*)?\\s*(\\d+(?:\\.\\d{2})?)\\s+(\\d+(?:\\.\\d{2}|,\\d{3})*(?:\\.\\d{2})?)\\s*(?:Rs\\.?|INR)?",
            Pattern.CASE_INSENSITIVE
        );
        
        // SBI Card format: DD Mon YY DESCRIPTION AMOUNT C/D (e.g., "12 Nov 25 DIRECT DEBIT PAYMENT(ACH) 13,483.82 C")
        static final Pattern SBI_CARD = Pattern.compile(
            "^\\s*(\\d{1,2})\\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\s+(\\d{2,4})\\s+(.+?)\\s+(\\d{2,}(?:\\.\\d{2})|\\d{1,3}(?:,\\d{3})+(?:\\.\\d{2})?|\\d+\\.\\d{2})\\s*([CDcd])?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE
        );

        // Quick date validation pattern for early filtering (supports DD/MM/YYYY and DD Mon YY)
        static final Pattern SIMPLE_DATE = Pattern.compile(
            "\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\s+\\d{2,4}",
            Pattern.CASE_INSENSITIVE
        );

        // Amount pattern for validation
        static final Pattern AMOUNT = Pattern.compile("\\d+(?:\\.\\d{2})|\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?");
        
        // Header detection patterns (compiled once)
        static final Pattern HEADER_TERMS = Pattern.compile(
            "(?i)\\b(?:date|transaction|description|narration|amount|debit|credit|withdrawal|deposit|balance|reference|remarks|details)\\b"
        );
        
        // Encryption detection in PDF headers
        static final Pattern ENCRYPTION_MARKERS = Pattern.compile("/(?:Encrypt|U |O )");
    }

    private static final DateTimeFormatter[] DATE_FORMATTERS = {
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yy"),
        DateTimeFormatter.ofPattern("dd-MM-yy"),
        DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    };

    // Enhanced datetime formatters for combined date-time parsing
    private static final DateTimeFormatter[] DATETIME_FORMATTERS = {
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"),
        DateTimeFormatter.ofPattern("dd/MM/yy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd/MM/yy HH:mm"),
        DateTimeFormatter.ofPattern("dd-MM-yy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd-MM-yy HH:mm")
    };

    public boolean isPDFPasswordProtected(MultipartFile file) {
        System.out.println("\n🔒 ========== OPTIMIZED PDF PASSWORD CHECK ========== 🔒");
        System.out.println("📄 File: " + file.getOriginalFilename());
        System.out.println("📊 File size: " + file.getSize() + " bytes");

        // Quick check by examining first few bytes for encryption markers
        try {
            byte[] header = new byte[Math.min(1024, (int) file.getSize())];
            try (var inputStream = file.getInputStream()) {
                int bytesRead = inputStream.read(header);
                String headerStr = new String(header, 0, bytesRead);
                
                // Use optimized regex pattern for encryption detection
                if (PatternCache.ENCRYPTION_MARKERS.matcher(headerStr).find()) {
                    System.out.println("✅ Quick header analysis: Found encryption markers");
                    System.out.println("🔒 PDF is likely password protected");
                    System.out.println("🏁 ========== OPTIMIZED PASSWORD CHECK COMPLETE ========== 🏁\n");
                    return true;
                }
            }
        } catch (Exception e) {
            System.out.println("⚠️ Header analysis failed, falling back to document loading");
        }

        // Fallback to document loading (with limited page access for performance)
        try (PDDocument document = PDDocument.load(file.getInputStream())) {
            // Only check basic document properties, don't load all pages
            if (document.isEncrypted()) {
                System.out.println("🔒 Document is encrypted but loaded without password");
                return false;
            }
            
            System.out.println("✅ PDF loaded successfully - NOT password protected");
            System.out.println("🏁 ========== OPTIMIZED PASSWORD CHECK COMPLETE ========== 🏁\n");
            return false;
        } catch (Exception e) {
            String message = e.getMessage();
            boolean isPasswordProtected = message != null &&
                   (message.toLowerCase().contains("password") ||
                    message.toLowerCase().contains("encrypted") ||
                    message.toLowerCase().contains("decrypt") ||
                    message.toLowerCase().contains("bad user password"));

            System.out.println("🔒 Exception-based detection: " + (isPasswordProtected ? "PASSWORD PROTECTED" : "NOT PASSWORD PROTECTED"));
            System.out.println("🏁 ========== OPTIMIZED PASSWORD CHECK COMPLETE ========== 🏁\n");
            return isPasswordProtected;
        }
    }

    public List<TransactionDTO> parsePDFFile(MultipartFile file, String password) throws IOException {
        System.out.println("\n📊 ========== OPTIMIZED PDF TRANSACTION PARSING ========== 📊");
        System.out.println("📄 File: " + file.getOriginalFilename());
        System.out.println("📊 File size: " + file.getSize() + " bytes");
        System.out.println("🔑 Password provided: " + (password != null && !password.isEmpty() ? "YES (length: " + password.length() + ")" : "NO"));

        try (PDDocument document = loadPDFDocument(file, password)) {
            System.out.println("✅ PDF document loaded successfully");
            System.out.println("📖 Number of pages: " + document.getNumberOfPages());
            System.out.println("🔓 Document is encrypted: " + document.isEncrypted());

            System.out.println("🔍 Starting optimized text extraction...");
            
            // Use streaming approach for memory efficiency
            String text = extractTextWithStreaming(document, document.getNumberOfPages(), false);
            System.out.println("✅ Text extraction completed");
            System.out.println("📊 Extracted text length: " + text.length() + " characters");

            // Use memory-efficient analysis with AI vision fallback
            PDFPreviewDTO preview = analyzePDFText(text, file.getOriginalFilename(), false, file, password);
            List<TransactionDTO> transactions = convertPreviewToTransactions(preview);
            
            // Clear large objects to help GC
            text = null;
            preview = null;
            
            System.out.println("🎯 Transaction extraction completed - Found " + transactions.size() + " transactions");
            System.out.println("🏁 ========== OPTIMIZED PDF PARSING COMPLETE ========== 🏁\n");

            return transactions;
        } catch (Exception e) {
            System.out.println("❌ PDF parsing failed:");
            System.out.println("    🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("    📝 Exception message: " + e.getMessage());
            System.out.println("🏁 ========== PDF TRANSACTION PARSING FAILED ========== 🏁\n");
            throw e;
        }
    }

    /**
     * Parse PDF file using column mapping configuration.
     * This method adapts the PDF parsing to work with the column mapping system.
     * Since PDFs use text extraction, we'll parse the text and apply the mapping logic.
     */
    public List<TransactionDTO> parseWithMapping(MultipartFile file, ColumnMappingDTO columnMapping,
                                               String accountNumber, String bankName) throws IOException {
        System.out.println("🔧 Parsing PDF with column mapping - Account: " + accountNumber + ", Bank: " + bankName);

        // Extract text from PDF first
        try (PDDocument document = loadPDFDocument(file, columnMapping.getPdfPassword())) {
            PDFTextStripper textStripper = new PDFTextStripper();
            String text = textStripper.getText(document);

            // Use the same successful approach as preview generation with AI fallback
            PDFPreviewDTO preview = analyzePDFText(text, file.getOriginalFilename(), false, file, columnMapping.getPdfPassword());
            List<TransactionDTO> transactions = convertPreviewToTransactions(preview);

            System.out.println("✅ PDF parsing with mapping completed - Found " + transactions.size() + " transactions");
            return transactions;
        }
    }

    /**
     * Extract transactions using proper column mapping configuration.
     * This ensures only data from the specified rows/columns is parsed, following Excel parser patterns.
     */
    private List<TransactionDTO> extractTransactionsWithMapping(String text, String fileName, ColumnMappingDTO columnMapping) {
        System.out.println("🔍 PDF transaction extraction with strict column mapping validation");
        System.out.println("📋 Template: " + columnMapping.getTemplateName());
        System.out.println("📊 Header row: " + columnMapping.getHeaderRowIndex());
        System.out.println("📊 Data starts: " + columnMapping.getDataStartRowIndex());
        System.out.println("🗂️  Field mappings: " + columnMapping.getFieldMappings());

        // Validate column mapping completeness
        if (!columnMapping.isComplete()) {
            throw new IllegalArgumentException("Column mapping is incomplete. Required fields: transactionDate, description, and at least one amount field");
        }

        List<TransactionDTO> transactions = new ArrayList<>();
        String[] lines = text.split("\n");

        System.out.println("📄 Total lines in PDF: " + lines.length);

        // Ensure we have valid row indices
        if (columnMapping.getDataStartRowIndex() >= lines.length) {
            System.out.println("❌ Data start row index " + columnMapping.getDataStartRowIndex() + " exceeds available lines (" + lines.length + ")");
            return transactions;
        }

        // Process only data rows (skip header and other content)
        for (int lineIndex = columnMapping.getDataStartRowIndex(); lineIndex < lines.length; lineIndex++) {
            String line = lines[lineIndex].trim();
            if (line.isEmpty()) {
                System.out.println("⏭️  Skipping empty line " + lineIndex);
                continue;
            }

            TransactionDTO transaction = parseTransactionRowWithMapping(line, columnMapping, fileName, lineIndex);
            if (transaction != null) {
                transactions.add(transaction);
                System.out.println("✅ Valid transaction from line " + lineIndex + ": " + transaction.getDescription());
            } else {
                System.out.println("❌ Skipped invalid transaction from line " + lineIndex + ": " + line);
            }
        }

        System.out.println("✅ Column mapping extraction completed - Found " + transactions.size() + " valid transactions");
        return transactions;
    }

    /**
     * Parse a transaction row using proper column mapping configuration.
     * This follows the same validation patterns as Excel parser.
     */
    private TransactionDTO parseTransactionRowWithMapping(String line, ColumnMappingDTO columnMapping, String fileName, int lineIndex) {
        try {
            System.out.println("🔍 ========== PDF ROW PARSING START (Line " + lineIndex + ") ========== 🔍");
            System.out.println("📝 Raw line: " + line);
            System.out.println("🗂️  Column mapping: " + columnMapping.getFieldMappings());

            // Split line into columns with enhanced logic for different PDF formats
            String[] columns = splitPDFLine(line);
            System.out.println("📊 Split into " + columns.length + " columns: " + java.util.Arrays.toString(columns));

            // Check if we have enough columns for the mapping
            int maxColumnIndex = columnMapping.getFieldMappings().values().stream()
                .mapToInt(Integer::intValue)
                .max()
                .orElse(-1);

            if (columns.length <= maxColumnIndex) {
                System.out.println("❌ Line has only " + columns.length + " columns, but mapping requires column " + maxColumnIndex);
                return null;
            }

            TransactionDTO.TransactionDTOBuilder builder = TransactionDTO.builder();

            // Parse required fields using exact column mapping

            // 1. Transaction Date (Required)
            Integer dateColumnIndex = columnMapping.getFieldMappings().get("transactionDate");
            if (dateColumnIndex == null) {
                System.out.println("❌ Missing transactionDate mapping");
                return null;
            }

            LocalDateTime transactionDateTime = parseDateTimeFromColumns(columns, columnMapping);
            if (transactionDateTime == null) {
                System.out.println("❌ Invalid transaction datetime in columns");
                return null;
            }
            builder.transactionDateTime(transactionDateTime);

            // 2. Description (Required)
            Integer descColumnIndex = columnMapping.getFieldMappings().get("description");
            if (descColumnIndex == null) {
                System.out.println("❌ Missing description mapping");
                return null;
            }

            String description = columns[descColumnIndex].trim();
            if (description.isEmpty()) {
                System.out.println("❌ Empty description in column " + descColumnIndex);
                return null;
            }
            builder.description(description);

            // 3. Amount fields (At least one required)
            BigDecimal debitAmount = null;
            BigDecimal creditAmount = null;

            // APPROACH 1: Separate debit/credit columns
            Integer debitColumnIndex = columnMapping.getFieldMappings().get("debitAmount");
            if (debitColumnIndex != null && debitColumnIndex < columns.length) {
                debitAmount = parseAmountFromColumn(columns[debitColumnIndex]);
                builder.debitAmount(debitAmount);
                System.out.println("💸 Debit from column " + debitColumnIndex + ": " + debitAmount);
            }

            Integer creditColumnIndex = columnMapping.getFieldMappings().get("creditAmount");
            if (creditColumnIndex != null && creditColumnIndex < columns.length) {
                creditAmount = parseAmountFromColumn(columns[creditColumnIndex]);
                builder.creditAmount(creditAmount);
                System.out.println("💰 Credit from column " + creditColumnIndex + ": " + creditAmount);
            }

            // APPROACH 2: Unified amount + transaction type column (PDF approach)
            Integer amountColumnIndex = columnMapping.getFieldMappings().get("amount");
            if (amountColumnIndex != null && amountColumnIndex < columns.length) {
                BigDecimal unifiedAmount = parseAmountFromColumn(columns[amountColumnIndex]);
                
                if (unifiedAmount != null && unifiedAmount.compareTo(BigDecimal.ZERO) > 0) {
                    boolean isAmountCredit = false;
                    boolean isAmountDebit = false;
                    
                    // Strategy 1: Check for explicit transaction type column (DR/CR indicator)
                    Integer transactionTypeIndex = columnMapping.getFieldMappings().get("transactionType");
                    if (transactionTypeIndex != null && transactionTypeIndex < columns.length) {
                        String transactionType = columns[transactionTypeIndex].trim();
                        if (!transactionType.isEmpty()) {
                            String typeIndicator = transactionType.toLowerCase().trim();
                            
                            // Enhanced DR/CR detection patterns
                            if (typeIndicator.equals("cr") || typeIndicator.equals("credit") || 
                                typeIndicator.equals("c") || typeIndicator.contains("credit")) {
                                isAmountCredit = true;
                                System.out.println("🔍 PDF Transaction type '" + transactionType + "' indicates CREDIT");
                            } else if (typeIndicator.equals("dr") || typeIndicator.equals("debit") || 
                                      typeIndicator.equals("d") || typeIndicator.contains("debit")) {
                                isAmountDebit = true;
                                System.out.println("🔍 PDF Transaction type '" + transactionType + "' indicates DEBIT");
                            } else {
                                System.out.println("🔍 PDF Unknown transaction type indicator: '" + transactionType + "', using fallback logic");
                            }
                        }
                    }
                    
                    // Strategy 2: Check for Cr/Dr indicators in the amount column itself
                    if (!isAmountCredit && !isAmountDebit) {
                        ParsedAmountResult parsedAmount = parseUnifiedAmountWithType(columns[amountColumnIndex], description);
                        if (parsedAmount != null) {
                            isAmountCredit = parsedAmount.isCredit;
                            isAmountDebit = !parsedAmount.isCredit;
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
                            System.out.println("🔍 PDF Context analysis: description indicates CREDIT");
                        } else {
                            // Default to debit for unclear cases
                            isAmountDebit = true;
                            System.out.println("🔍 PDF Context analysis: defaulting to DEBIT (no clear credit indicators)");
                        }
                    }
                    
                    // Assign amount based on determined type
                    if (isAmountCredit) {
                        creditAmount = unifiedAmount;
                        builder.creditAmount(creditAmount);
                        System.out.println("💰 PDF Unified amount " + unifiedAmount + " assigned as CREDIT");
                    } else if (isAmountDebit) {
                        debitAmount = unifiedAmount;
                        builder.debitAmount(debitAmount);
                        System.out.println("💸 PDF Unified amount " + unifiedAmount + " assigned as DEBIT");
                    }
                }
            }

            // Validate that at least one amount was found
            if ((debitAmount == null || debitAmount.compareTo(BigDecimal.ZERO) == 0) &&
                (creditAmount == null || creditAmount.compareTo(BigDecimal.ZERO) == 0)) {
                System.out.println("❌ PDF No valid amounts found - D:" + debitAmount + " C:" + creditAmount);
                return null;
            }

            // Set additional fields
            builder.transactionSource(fileName);
            builder.isExpense(debitAmount != null);
            builder.isIncome(creditAmount != null);

            TransactionDTO transaction = builder.build();
            System.out.println("✅ ========== PDF TRANSACTION SUCCESSFULLY PARSED ========== ✅");
            System.out.println("📅 Date: " + transaction.getTransactionDateTime());
            System.out.println("📝 Description: " + transaction.getDescription());
            System.out.println("💸 Debit: " + transaction.getDebitAmount());
            System.out.println("💰 Credit: " + transaction.getCreditAmount());
            System.out.println("🏷️  Expense: " + transaction.getIsExpense());
            System.out.println("🏷️  Income: " + transaction.getIsIncome());
            System.out.println("📄 Source: " + transaction.getTransactionSource());
            System.out.println("🔍 ========== PDF ROW PARSING SUCCESS ========== 🔍");

            return transaction;

        } catch (Exception e) {
            System.out.println("❌ ========== PDF ROW PARSING FAILED ========== ❌");
            System.out.println("🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("📝 Exception message: " + e.getMessage());
            System.out.println("📍 Line index: " + lineIndex);
            System.out.println("📝 Raw line: " + line);
            e.printStackTrace();
            System.out.println("🔍 ========== PDF ROW PARSING FAILED END ========== 🔍");
            return null;
        }
    }

    private PDDocument loadPDFDocument(MultipartFile file, String password) throws IOException {
        System.out.println("    🔐 ========== PDF DOCUMENT LOADING ========== 🔐");
        System.out.println("    📄 File: " + file.getOriginalFilename());
        System.out.println("    🔑 Password attempt: " + (password != null && !password.trim().isEmpty() ? "WITH PASSWORD" : "WITHOUT PASSWORD"));

        try {
            PDDocument document;
            if (password != null && !password.trim().isEmpty()) {
                System.out.println("    🔓 Attempting to load with provided password...");
                document = PDDocument.load(file.getInputStream(), password);
                System.out.println("    ✅ Successfully loaded with password");
            } else {
                System.out.println("    🔓 Attempting to load without password...");
                document = PDDocument.load(file.getInputStream());
                System.out.println("    ✅ Successfully loaded without password");
            }

            System.out.println("    📖 Document pages: " + document.getNumberOfPages());
            System.out.println("    🔒 Document encrypted: " + document.isEncrypted());
            System.out.println("    🔐 ========== PDF DOCUMENT LOADING SUCCESS ========== 🔐");

            return document;
        } catch (Exception e) {
            System.out.println("    ❌ PDF document loading failed:");
            System.out.println("        🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("        📝 Exception message: " + e.getMessage());
            System.out.println("        🔍 Stack trace preview: " + e.getStackTrace()[0]);
            System.out.println("    🔐 ========== PDF DOCUMENT LOADING FAILED ========== 🔐");
            throw e;
        }
    }

    private List<TransactionDTO> extractTransactions(String text, String fileName) {
        System.out.println("        💳 ========== TRANSACTION EXTRACTION START ========== 💳");
        System.out.println("        📄 File: " + fileName);
        System.out.println("        📊 Text length: " + text.length() + " characters");

        List<TransactionDTO> transactions = new ArrayList<>();
        String[] lines = text.split("\n");
        System.out.println("        📋 Total lines: " + lines.length);

        int processedLines = 0;
        int emptyLines = 0;
        int validTransactions = 0;

        System.out.println("        🔍 Processing lines for transaction patterns...");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            processedLines++;

            if (line.isEmpty()) {
                emptyLines++;
                continue;
            }

            // Log every 10th line or important lines for debugging
            if (i % 10 == 0 || line.length() > 50) {
                System.out.println(String.format("        📍 Line %4d: %s", i + 1, line.length() > 100 ? line.substring(0, 100) + "..." : line));
            }

            TransactionDTO transaction = parseTransactionLine(line, fileName);
            if (transaction != null) {
                validTransactions++;
                transactions.add(transaction);
                System.out.println(String.format("        ✅ Transaction #%d extracted from line %d", validTransactions, i + 1));
                System.out.println("            📅 Date: " + transaction.getTransactionDateTime());
                System.out.println("            📝 Description: " + transaction.getDescription());
                System.out.println("            💰 Debit: " + transaction.getDebitAmount());
                System.out.println("            💳 Credit: " + transaction.getCreditAmount());
            }
        }

        System.out.println("        📊 ========== EXTRACTION SUMMARY ========== 📊");
        System.out.println("        📈 Total lines processed: " + processedLines);
        System.out.println("        📈 Empty lines skipped: " + emptyLines);
        System.out.println("        ✅ Valid transactions found: " + validTransactions);
        System.out.println("        📊 Success rate: " + String.format("%.1f%%", processedLines > 0 ? (validTransactions * 100.0 / processedLines) : 0));
        System.out.println("        💳 ========== TRANSACTION EXTRACTION COMPLETE ========== 💳");

        return transactions;
    }

    private TransactionDTO parseTransactionLine(String line, String fileName) {
        System.out.println("            🔍 ========== LINE PARSING ATTEMPT ========== 🔍");
        System.out.println("            📝 Line: " + line);

        // Try Neo Coins enhanced pattern first (highest priority for Neo Coins format)
        Matcher neoCoinsEnhancedMatcher = PatternCache.NEO_COINS_ENHANCED.matcher(line);
        if (neoCoinsEnhancedMatcher.find()) {
            System.out.println("            🎯 Neo Coins Enhanced Pattern: " + PatternCache.NEO_COINS_ENHANCED.pattern());
            System.out.println("            ✅ Neo Coins Enhanced Pattern MATCHED! Extracting groups...");

            try {
                String dateStr = neoCoinsEnhancedMatcher.group(1);
                String description = neoCoinsEnhancedMatcher.group(2).trim();
                String baseNeuCoins = neoCoinsEnhancedMatcher.group(3);
                String amountStr = neoCoinsEnhancedMatcher.group(4);

                System.out.println("            📊 Neo Coins Enhanced - Extracted groups:");
                System.out.println("                📅 Date string: '" + dateStr + "'");
                System.out.println("                📝 Description: '" + description + "'");
                System.out.println("                🪙 Base Neu Coins: '" + baseNeuCoins + "'");
                System.out.println("                💰 Amount string: '" + amountStr + "'");

                LocalDateTime transactionDateTime = parseDateTimeFromString(dateStr, null);
                if (transactionDateTime == null) {
                    System.out.println("            ❌ Failed to parse datetime: " + dateStr);
                    System.out.println("            🔍 ========== LINE PARSING FAILED ========== 🔍");
                    return null;
                }
                System.out.println("            ✅ DateTime parsed: " + transactionDateTime);

                return buildNeoCoinsTransactionFromParsedData(dateStr, description, baseNeuCoins, amountStr, fileName, transactionDateTime);

            } catch (Exception e) {
                System.out.println("            ❌ EXCEPTION during Neo Coins enhanced pattern parsing:");
                System.out.println("                🔍 Exception type: " + e.getClass().getSimpleName());
                System.out.println("                📝 Exception message: " + e.getMessage());
            }
        }

        // Try basic Neo Coins pattern
        Matcher neoCoinsMatcher = PatternCache.NEO_COINS_BASIC.matcher(line);
        if (neoCoinsMatcher.find()) {
            System.out.println("            🎯 Neo Coins Pattern: " + PatternCache.NEO_COINS_BASIC.pattern());
            System.out.println("            ✅ Neo Coins Pattern MATCHED! Extracting groups...");

            try {
                String dateStr = neoCoinsMatcher.group(1);
                String description = neoCoinsMatcher.group(2).trim();
                String baseNeuCoins = neoCoinsMatcher.group(3);
                String amountStr = neoCoinsMatcher.group(4);

                System.out.println("            📊 Neo Coins - Extracted groups:");
                System.out.println("                📅 Date string: '" + dateStr + "'");
                System.out.println("                📝 Description: '" + description + "'");
                System.out.println("                🪙 Base Neu Coins: '" + baseNeuCoins + "'");
                System.out.println("                💰 Amount string: '" + amountStr + "'");

                LocalDateTime transactionDateTime = parseDateTimeFromString(dateStr, null);
                if (transactionDateTime == null) {
                    System.out.println("            ❌ Failed to parse datetime: " + dateStr);
                    System.out.println("            🔍 ========== LINE PARSING FAILED ========== 🔍");
                    return null;
                }
                System.out.println("            ✅ DateTime parsed: " + transactionDateTime);

                return buildNeoCoinsTransactionFromParsedData(dateStr, description, baseNeuCoins, amountStr, fileName, transactionDateTime);

            } catch (Exception e) {
                System.out.println("            ❌ EXCEPTION during Neo Coins pattern parsing:");
                System.out.println("                🔍 Exception type: " + e.getClass().getSimpleName());
                System.out.println("                📝 Exception message: " + e.getMessage());
            }
        }

        // Try enhanced pattern (with time)
        Matcher matcherWithTime = PatternCache.TRANSACTION_WITH_TIME.matcher(line);
        if (matcherWithTime.find()) {
            System.out.println("            🎯 Enhanced Pattern (with time): " + PatternCache.TRANSACTION_WITH_TIME.pattern());
            System.out.println("            ✅ Enhanced Pattern MATCHED! Extracting groups...");

            try {
                String dateStr = matcherWithTime.group(1);
                String timeStr = matcherWithTime.group(2);
                String description = matcherWithTime.group(3).trim();
                String amountStr = matcherWithTime.group(4);
                String crDr = matcherWithTime.group(5);

                System.out.println("            📊 Extracted groups:");
                System.out.println("                📅 Date string: '" + dateStr + "'");
                System.out.println("                🕒 Time string: '" + timeStr + "'");
                System.out.println("                📝 Description: '" + description + "'");
                System.out.println("                💰 Amount string: '" + amountStr + "'");
                System.out.println("                🔄 Credit/Debit: '" + crDr + "'");

                System.out.println("            🔄 Processing extracted data...");

                LocalDateTime transactionDateTime = parseDateTimeFromString(dateStr, timeStr);
                if (transactionDateTime == null) {
                    System.out.println("            ❌ Failed to parse datetime: " + dateStr + " " + timeStr);
                    System.out.println("            🔍 ========== LINE PARSING FAILED ========== 🔍");
                    return null;
                }
                System.out.println("            ✅ DateTime parsed: " + transactionDateTime);

                return buildTransactionFromParsedData(dateStr, timeStr, description, amountStr, crDr, fileName, transactionDateTime);

            } catch (Exception e) {
                System.out.println("            ❌ EXCEPTION during enhanced pattern parsing:");
                System.out.println("                🔍 Exception type: " + e.getClass().getSimpleName());
                System.out.println("                📝 Exception message: " + e.getMessage());
            }
        }

        // Fallback to original pattern (without time)
        System.out.println("            🎯 Fallback Pattern (without time): " + PatternCache.TRANSACTION_BASIC.pattern());
        Matcher matcher = PatternCache.TRANSACTION_BASIC.matcher(line);
        if (!matcher.find()) {
            System.out.println("            ❌ Both patterns did NOT match");
            System.out.println("            🔍 ========== LINE PARSING FAILED ========== 🔍");
            return null;
        }

        System.out.println("            ✅ Fallback Pattern MATCHED! Extracting groups...");

        try {
            String dateStr = matcher.group(1);
            String description = matcher.group(2).trim();
            String amountStr = matcher.group(3);
            String crDr = matcher.group(4);

            System.out.println("            📊 Extracted groups:");
            System.out.println("                📅 Date string: '" + dateStr + "'");
            System.out.println("                📝 Description: '" + description + "'");
            System.out.println("                💰 Amount string: '" + amountStr + "'");
            System.out.println("                🔄 Credit/Debit: '" + crDr + "'");

            System.out.println("            🔄 Processing extracted data...");

            LocalDateTime transactionDateTime = parseDateTimeFromString(dateStr, null);
            if (transactionDateTime == null) {
                System.out.println("            ❌ Failed to parse datetime: " + dateStr);
                System.out.println("            🔍 ========== LINE PARSING FAILED ========== 🔍");
                return null;
            }
            System.out.println("            ✅ DateTime parsed: " + transactionDateTime);

            return buildTransactionFromParsedData(dateStr, null, description, amountStr, crDr, fileName, transactionDateTime);

        } catch (Exception e) {
            System.out.println("            ❌ EXCEPTION during parsing:");
            System.out.println("                🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("                📝 Exception message: " + e.getMessage());
            System.out.println("                📝 Line being parsed: " + line);
            e.printStackTrace();
            System.out.println("            🔍 ========== LINE PARSING FAILED ========== 🔍");
            return null;
        }
    }

    /**
     * Helper method to build TransactionDTO from parsed data components
     */
    private TransactionDTO buildTransactionFromParsedData(String dateStr, String timeStr, String description,
                                                          String amountStr, String crDr, String fileName,
                                                          LocalDateTime transactionDateTime) {
        try {
            BigDecimal amount = new BigDecimal(amountStr);
            System.out.println("            ✅ Amount parsed: " + amount);

            // Determine if transaction is credit
            boolean isCredit = determineTransactionType(crDr, description);
            System.out.println("            🔄 Transaction type analysis:");
            System.out.println("                🔍 Cr/Dr indicator: '" + crDr + "'");
            System.out.println("                📝 Description: '" + description + "'");
            System.out.println("                💰 Is credit: " + isCredit);
            System.out.println("                💳 Is debit: " + !isCredit);

            TransactionDTO.TransactionDTOBuilder builder = TransactionDTO.builder()
                    .transactionDateTime(transactionDateTime)
                    .description(description)
                    .isExpense(!isCredit)
                    .isIncome(isCredit)
                    .transactionSource(fileName);

            if (isCredit) {
                builder.creditAmount(amount);
                System.out.println("            ✅ Set as CREDIT transaction: " + amount);
            } else {
                builder.debitAmount(amount);
                System.out.println("            ✅ Set as DEBIT transaction: " + amount);
            }

            TransactionDTO transaction = builder.build();
            System.out.println("            🎯 TRANSACTION BUILT SUCCESSFULLY:");
            System.out.println("                📅 Date: " + transaction.getTransactionDateTime());
            System.out.println("                📝 Description: '" + transaction.getDescription());
            System.out.println("                💰 Debit: " + transaction.getDebitAmount());
            System.out.println("                💳 Credit: " + transaction.getCreditAmount());
            System.out.println("                🏷️  Is Expense: " + transaction.getIsExpense());
            System.out.println("                🏷️  Is Income: " + transaction.getIsIncome());
            System.out.println("                📄 Source: " + transaction.getTransactionSource());

            if (timeStr != null) {
                System.out.println("                🕒 Time component: " + timeStr + " (combined into datetime)");
            }

            System.out.println("            🔍 ========== LINE PARSING SUCCESS ========== 🔍");

            return transaction;

        } catch (Exception e) {
            System.out.println("            ❌ EXCEPTION during transaction building:");
            System.out.println("                🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("                📝 Exception message: " + e.getMessage());
            return null;
        }
    }

    /**
     * Helper class for parsed amount results with credit/debit classification
     */
    private static class ParsedAmountResult {
        final BigDecimal amount;
        final boolean isCredit;

        ParsedAmountResult(BigDecimal amount, boolean isCredit) {
            this.amount = amount;
            this.isCredit = isCredit;
        }
    }

    /**
     * Intelligently split PDF line into columns based on detected format
     */
    private String[] splitPDFLine(String line) {
        // Remove extra whitespace and normalize
        line = line.trim().replaceAll("\\s+", " ");

        // Pattern 1: HDFC Credit Card format - DD/MM/YYYY HH:MM:SS DESCRIPTION AMOUNT CR/DR
        // Look for date pattern followed by time pattern
        if (line.matches(".*\\d{2}/\\d{2}/\\d{4}\\s+\\d{2}:\\d{2}:\\d{2}.*")) {
            return splitHDFCCreditCardLine(line);
        }

        // Pattern 2: Standard bank statement - DD/MM/YYYY DESCRIPTION DEBIT CREDIT BALANCE
        // Multiple spaces or tabs separate columns
        if (line.contains("\\t") || line.matches(".*\\s{2,}.*")) {
            return line.split("\\s{2,}|\\t");
        }

        // Pattern 3: Simple format - single spaces, need intelligent splitting
        return splitSimpleSpacedLine(line);
    }

    /**
     * Split HDFC Credit Card format: DD/MM/YYYY HH:MM:SS DESCRIPTION AMOUNT CR/DR
     * Returns 4 columns: [DateTime, Description, Amount, TransactionType] to match expected format
     */
    private String[] splitHDFCCreditCardLine(String line) {
        List<String> columns = new ArrayList<>();

        // Use regex to extract components - improved pattern to handle comma-separated amounts
        Pattern hdfcPattern = Pattern.compile(
            "(\\d{2}/\\d{2}/\\d{4})\\s+(\\d{2}:\\d{2}:\\d{2})\\s+(.+?)\\s+(\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?)\\s*(Cr|Dr)?\\b",
            Pattern.CASE_INSENSITIVE
        );

        Matcher matcher = hdfcPattern.matcher(line);
        if (matcher.find()) {
            // Combine date and time into single datetime column 
            String datetime = matcher.group(1) + " " + matcher.group(2);
            columns.add(datetime); // Combined DateTime
            columns.add(matcher.group(3).trim()); // Description
            columns.add(matcher.group(4)); // Amount
            
            // Always add transaction type - default to empty string if not present
            String transactionType = matcher.group(5);
            if (transactionType != null) {
                columns.add(transactionType); // Explicit Cr/Dr indicator
            } else {
                columns.add(""); // Default empty transaction type for unified amount processing
            }

            System.out.println("HDFC Credit Card format detected (4-column format):");
            System.out.println("  DateTime: " + datetime);
            System.out.println("  Description: " + matcher.group(3).trim());
            System.out.println("  Amount: " + matcher.group(4));
            System.out.println("  Type: " + (transactionType != null ? transactionType : "(empty - will be determined by amount analysis)"));
        } else {
            // Fallback to simple space splitting
            String[] parts = line.split("\\s+");
            // Ensure we always return at least 4 columns for consistency
            List<String> fallbackColumns = new ArrayList<>();
            for (int i = 0; i < Math.max(4, parts.length); i++) {
                if (i < parts.length) {
                    fallbackColumns.add(parts[i]);
                } else {
                    fallbackColumns.add(""); // Fill missing columns with empty strings
                }
            }
            return fallbackColumns.toArray(new String[0]);
        }

        return columns.toArray(new String[0]);
    }

    /**
     * Split simple space-separated lines intelligently
     */
    private String[] splitSimpleSpacedLine(String line) {
        // For lines with single spaces, we need to be more intelligent
        // This is a basic implementation - can be enhanced based on specific bank formats

        List<String> columns = new ArrayList<>();
        String[] parts = line.split("\\s+");

        // Try to identify common patterns
        int i = 0;

        // First part: usually date
        if (i < parts.length && parts[i].matches("\\d{2}[/-]\\d{2}[/-]\\d{4}")) {
            columns.add(parts[i++]);
        }

        // Second part: might be time
        if (i < parts.length && parts[i].matches("\\d{2}:\\d{2}:\\d{2}")) {
            columns.add(parts[i++]);
        }

        // Description: collect until we find an amount-like pattern
        StringBuilder description = new StringBuilder();
        while (i < parts.length && !parts[i].matches("\\d+(?:\\.\\d{2})?") &&
               !parts[i].equalsIgnoreCase("Cr") && !parts[i].equalsIgnoreCase("Dr")) {
            if (description.length() > 0) description.append(" ");
            description.append(parts[i++]);
        }

        if (description.length() > 0) {
            columns.add(description.toString());
        }

        // Remaining parts: amounts and indicators
        while (i < parts.length) {
            columns.add(parts[i++]);
        }

        return columns.toArray(new String[0]);
    }

    /**
     * Parse datetime from columns (date and optional time columns)
     */
    private LocalDateTime parseDateTimeFromColumns(String[] columns, ColumnMappingDTO columnMapping) {
        // Get date column
        Integer dateColumnIndex = columnMapping.getFieldMappings().get("transactionDate");
        if (dateColumnIndex == null || dateColumnIndex >= columns.length) {
            return null;
        }

        String dateText = columns[dateColumnIndex];

        // Check if there's a separate time column
        Integer timeColumnIndex = columnMapping.getFieldMappings().get("transactionTime");
        String timeText = null;

        if (timeColumnIndex != null && timeColumnIndex < columns.length) {
            timeText = columns[timeColumnIndex];
        }

        return parseDateTimeFromString(dateText, timeText);
    }

    /**
     * Parse datetime from date string and optional time string
     */
    private LocalDateTime parseDateTimeFromString(String dateText, String timeText) {
        if (dateText == null || dateText.trim().isEmpty()) {
            return null;
        }

        try {
            String cleanDateText = dateText.trim();
            
            // STRATEGY 1: Try to parse as complete datetime (for HDFC credit card format: "02/08/2025 18:43:51")
            if (cleanDateText.contains(" ") && cleanDateText.contains(":")) {
                System.out.println("🔍 Attempting combined datetime parsing for: " + cleanDateText);
                for (DateTimeFormatter formatter : DATETIME_FORMATTERS) {
                    try {
                        LocalDateTime dateTime = LocalDateTime.parse(cleanDateText, formatter);
                        System.out.println("✅ Successfully parsed combined datetime: " + dateTime + " using format: " + formatter);
                        return dateTime;
                    } catch (Exception ignored) {
                        // Continue trying other formats
                    }
                }
                System.out.println("⚠️ Combined datetime parsing failed, falling back to separate date/time parsing");
            }

            // STRATEGY 2: Parse separate date and time components (traditional approach)
            LocalDate date = null;

            // Try to parse with date-only formats
            for (DateTimeFormatter formatter : DATE_FORMATTERS) {
                try {
                    date = LocalDate.parse(cleanDateText, formatter);
                    System.out.println("✅ Successfully parsed date: " + date + " using format: " + formatter);
                    break;
                } catch (Exception ignored) {
                }
            }

            if (date == null) {
                System.out.println("❌ Failed to parse date with any format: " + dateText);
                return null;
            }

            // Parse time part
            LocalTime time = LocalTime.of(0, 0, 0); // Default to midnight

            if (timeText != null && !timeText.trim().isEmpty()) {
                try {
                    String cleanTimeText = timeText.trim();

                    // Common time formats
                    DateTimeFormatter[] timeFormatters = {
                        DateTimeFormatter.ofPattern("HH:mm:ss"),
                        DateTimeFormatter.ofPattern("HH:mm"),
                        DateTimeFormatter.ofPattern("H:mm:ss"),
                        DateTimeFormatter.ofPattern("H:mm")
                    };

                    for (DateTimeFormatter timeFormatter : timeFormatters) {
                        try {
                            time = LocalTime.parse(cleanTimeText, timeFormatter);
                            System.out.println("✅ Successfully parsed time: " + time);
                            break;
                        } catch (Exception ignored) {
                        }
                    }
                } catch (Exception e) {
                    System.out.println("⚠️ Failed to parse time: " + timeText + ", using default 00:00:00");
                }
            }

            LocalDateTime result = LocalDateTime.of(date, time);
            System.out.println("✅ Final parsed datetime: " + result);
            return result;

        } catch (Exception e) {
            System.out.println("❌ Exception during datetime parsing - date: " + dateText + ", time: " + timeText + ", error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Parse amount from a column value
     */
    private BigDecimal parseAmountFromColumn(String amountText) {
        if (amountText == null || amountText.trim().isEmpty() || amountText.equals("-")) {
            return null;
        }

        try {
            // Clean the amount text
            String cleanAmount = amountText.trim()
                .replaceAll("[^\\d.,+-]", "") // Keep only digits, decimals, commas, and signs
                .replace(",", ""); // Remove commas

            if (cleanAmount.isEmpty()) {
                return null;
            }

            return new BigDecimal(cleanAmount);
        } catch (Exception e) {
            System.out.println("Failed to parse amount: " + amountText);
            return null;
        }
    }

    /**
     * Parse unified amount with automatic credit/debit classification
     */
    private ParsedAmountResult parseUnifiedAmountWithType(String amountText, String description) {
        if (amountText == null || amountText.trim().isEmpty()) {
            return new ParsedAmountResult(null, false);
        }

        // Check for explicit Cr/Dr indicators in the amount text
        boolean hasCredit = amountText.toLowerCase().contains("cr") ||
                           amountText.toLowerCase().contains("credit");
        boolean hasDebit = amountText.toLowerCase().contains("dr") ||
                          amountText.toLowerCase().contains("debit");

        // Parse the numeric amount
        BigDecimal amount = parseAmountFromColumn(amountText);
        if (amount == null) {
            return new ParsedAmountResult(null, false);
        }

        // Determine credit/debit classification
        boolean isCredit = false;

        if (hasCredit) {
            isCredit = true;
        } else if (hasDebit) {
            isCredit = false;
        } else {
            // No explicit indicator, use intelligent classification
            isCredit = determineTransactionType(null, description);
        }

        return new ParsedAmountResult(amount, isCredit);
    }

    /**
     * Determine if transaction is credit or debit based on indicator and description
     */
    private boolean determineTransactionType(String crDr, String description) {
        // First check explicit indicator
        if (crDr != null) {
            boolean isCrIndicator = crDr.equalsIgnoreCase("Cr") || crDr.equalsIgnoreCase("Credit");
            System.out.println("                🔍 Explicit indicator found: " + crDr + " → " + (isCrIndicator ? "Credit" : "Debit"));
            return isCrIndicator;
        }

        // If no explicit indicator, analyze description for credit patterns
        if (description != null) {
            String descLower = description.toLowerCase();

            // Credit indicators in description
            String[] creditKeywords = {
                "neo coins", "neo coin", "neocoins", "neocoin",  // Neo Coins specifically
                "cashback", "cash back", "reward", "refund", "reversal",
                "credit", "deposit", "interest", "bonus", "rebate",
                "voucher", "gift", "return", "adjustment cr", "cr adjustment"
            };

            for (String keyword : creditKeywords) {
                if (descLower.contains(keyword)) {
                    System.out.println("                🎯 Credit keyword detected: '" + keyword + "' in description");
                    return true;
                }
            }

            System.out.println("                ℹ️  No credit keywords found, defaulting to debit");
        }

        // Default to debit if no clear indicators
        return false;
    }

    private LocalDate parseDate(String dateStr) {
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(dateStr, formatter);
            } catch (Exception ignored) {
            }
        }
        throw new IllegalArgumentException("Could not parse date: " + dateStr);
    }

    private BigDecimal parseAmount(String amountStr) {
        if (amountStr == null || amountStr.trim().isEmpty()) {
            return null;
        }

        try {
            // Remove commas and clean the amount string
            String cleanAmount = amountStr.trim()
                    .replaceAll(",", "")  // Remove commas
                    .replaceAll("\\s+", ""); // Remove spaces

            return new BigDecimal(cleanAmount);
        } catch (NumberFormatException e) {
            System.out.println("❌ Failed to parse amount: " + amountStr);
            return null;
        }
    }

    public PDFPreviewDTO generatePDFPreview(MultipartFile file, String password) throws IOException {
        System.out.println("\n🔍 ========== OPTIMIZED PDF PREVIEW GENERATION ========== 🔍");
        System.out.println("📄 File: " + file.getOriginalFilename());
        System.out.println("📊 File size: " + file.getSize() + " bytes");
        System.out.println("🔑 Password provided: " + (password != null && !password.isEmpty() ? "YES" : "NO"));

        String text;
        try (PDDocument document = loadPDFDocument(file, password)) {
            System.out.println("✅ PDF document loaded for preview");
            
            // Implement streaming processing for large files
            int pageCount = document.getNumberOfPages();
            text = extractTextWithStreaming(document, pageCount, true); // Preview mode
            
            System.out.println("✅ Streaming text extraction completed for preview");
            System.out.println("📊 Extracted text length: " + text.length() + " characters");

        } catch (Exception e) {
            System.out.println("❌ PDF preview generation failed during text extraction:");
            System.out.println("    🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("    📝 Exception message: " + e.getMessage());
            System.out.println("🏁 ========== PDF PREVIEW GENERATION FAILED ========== 🏁\n");
            throw e;
        }

        System.out.println("🔍 Starting PDF text analysis for column mapping...");
        PDFPreviewDTO preview = analyzePDFText(text, file.getOriginalFilename(), true, file, password); // Use preview mode with AI fallback
        
        System.out.println("✅ PDF preview generation completed");
        System.out.println("📊 Preview summary:");
        System.out.println("    🏷️  Headers detected: " + preview.getHeaders().size());
        System.out.println("    📋 Preview rows: " + preview.getPreviewRows().size());
        System.out.println("    🧠 Field suggestions: " + preview.getFieldSuggestions().size());
        System.out.println("🏁 ========== OPTIMIZED PDF PREVIEW COMPLETE ========== 🏁\n");

        return preview;
    }

    /**
     * Generate progressive PDF preview for upload-with-mapping workflow
     * Returns initial preview with first 20 transactions for quick feedback
     */
    public PDFPreviewDTO generateProgressivePDFPreview(MultipartFile file, String password, int maxPreviewRows) throws IOException {
        System.out.println("\n🚀 ========== PROGRESSIVE PDF PREVIEW ========== 🚀");
        System.out.println("📄 File: " + file.getOriginalFilename());
        System.out.println("📊 File size: " + file.getSize() + " bytes");
        System.out.println("🔢 Max preview rows: " + maxPreviewRows);

        String text;
        try (PDDocument document = loadPDFDocument(file, password)) {
            System.out.println("✅ PDF document loaded for progressive preview");
            
            // For progressive preview, process minimal pages
            int pageCount = document.getNumberOfPages();
            int pagesToProcess = Math.min(pageCount, 5); // Even more limited for progressive
            
            PDFTextStripper textStripper = new PDFTextStripper();
            textStripper.setStartPage(1);
            textStripper.setEndPage(pagesToProcess);
            
            text = textStripper.getText(document);
            System.out.println("✅ Progressive text extraction: " + text.length() + " characters from " + pagesToProcess + " pages");

        } catch (Exception e) {
            System.out.println("❌ Progressive preview failed:");
            System.out.println("    📝 Exception: " + e.getMessage());
            throw e;
        }

        // Quick analysis with early termination
        PDFPreviewDTO preview = analyzeTextForProgressivePreview(text, file.getOriginalFilename(), maxPreviewRows);
        
        System.out.println("✅ Progressive preview completed: " + preview.getPreviewRows().size() + " rows");
        System.out.println("🚀 ========== PROGRESSIVE PREVIEW COMPLETE ========== 🚀\n");

        return preview;
    }

    /**
     * Analyze text for progressive preview with early termination
     */
    private PDFPreviewDTO analyzeTextForProgressivePreview(String text, String fileName, int maxRows) {
        String[] lines = text.split("\n");
        List<List<String>> previewRows = new ArrayList<>();
        List<String> headers = new ArrayList<>();
        List<Integer> suggestedHeaderRows = new ArrayList<>();
        Map<String, PDFPreviewDTO.FieldSuggestion> fieldSuggestions = new HashMap<>();
        
        int transactionCount = 0;
        
        // Quick scan for patterns, stop when we have enough
        for (int i = 0; i < lines.length && transactionCount < maxRows; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.length() < 10) continue;
            
            // Try quick pattern matching
            if (PatternCache.SIMPLE_DATE.matcher(line).find() && line.length() > 20) {
                if (parseTransactionLine(line, headers, previewRows, suggestedHeaderRows, i)) {
                    transactionCount++;
                    if (transactionCount >= maxRows) {
                        System.out.println("🚀 Progressive preview: early termination at " + transactionCount + " transactions");
                        break;
                    }
                }
            }
        }
        
        // Generate basic field suggestions
        if (headers.size() >= 3) {
            fieldSuggestions.put("transactionDate", 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName("transactionDate")
                    .columnIndex(0)
                    .confidence(0.8)
                    .reason("Progressive pattern detection")
                    .build());
            fieldSuggestions.put("description", 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName("description")
                    .columnIndex(1)
                    .confidence(0.7)
                    .reason("Progressive pattern detection")
                    .build());
            fieldSuggestions.put("amount", 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName("amount")
                    .columnIndex(2)
                    .confidence(0.7)
                    .reason("Progressive pattern detection")
                    .build());
        }
        
        return PDFPreviewDTO.builder()
                .fileName(fileName)
                .headers(headers)
                .previewRows(previewRows)
                .totalRows(previewRows.size())
                .totalColumns(headers.size())
                .suggestedHeaderRows(suggestedHeaderRows)
                .fieldSuggestions(fieldSuggestions)
                .extractedText(text.length() > 10000 ? text.substring(0, 10000) + "..." : text) // Truncated for progressive
                .passwordRequired(false)
                .build();
    }

    /**
     * Extract text with streaming approach for large files
     */
    private String extractTextWithStreaming(PDDocument document, int pageCount, boolean isPreview) throws IOException {
        PDFTextStripper textStripper = new PDFTextStripper();
        StringBuilder result = new StringBuilder();
        
        if (isPreview) {
            // For preview, only process first 10 pages or until we have enough data
            int pagesToProcess = Math.min(pageCount, 10);
            System.out.println("📖 Preview mode: processing first " + pagesToProcess + " pages of " + pageCount);
            
            for (int page = 1; page <= pagesToProcess; page++) {
                textStripper.setStartPage(page);
                textStripper.setEndPage(page);
                
                String pageText = textStripper.getText(document);
                result.append(pageText);
                
                // Early termination if we have enough transaction data for preview
                if (result.length() > 50000 || countTransactionLikeLines(result.toString()) >= 50) {
                    System.out.println("🚀 Early termination: sufficient data for preview (page " + page + ")");
                    break;
                }
            }
        } else {
            // For full processing, use streaming approach for large files
            if (pageCount > 50) {
                System.out.println("📖 Large file: streaming " + pageCount + " pages in batches");
                
                // Process in batches of 20 pages to manage memory
                for (int startPage = 1; startPage <= pageCount; startPage += 20) {
                    int endPage = Math.min(startPage + 19, pageCount);
                    
                    textStripper.setStartPage(startPage);
                    textStripper.setEndPage(endPage);
                    
                    String batchText = textStripper.getText(document);
                    result.append(batchText);
                    
                    System.out.println("📄 Processed pages " + startPage + "-" + endPage + " (" + batchText.length() + " chars)");
                    
                    // Force garbage collection between batches for large files
                    if (pageCount > 100 && startPage % 40 == 1) {
                        System.gc();
                    }
                }
            } else {
                // Standard processing for smaller files
                String text = textStripper.getText(document);
                result.append(text);
            }
        }
        
        return result.toString();
    }
    
    /**
     * Quick count of transaction-like lines for early termination
     */
    private int countTransactionLikeLines(String text) {
        String[] lines = text.split("\n");
        int count = 0;
        
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.length() > 20 && PatternCache.SIMPLE_DATE.matcher(trimmed).find()) {
                count++;
            }
        }
        
        return count;
    }

    /**
     * Enhanced header detection result containing header information and position data
     */
    private static class HeaderDetectionResult {
        private final List<String> headers;
        private final int headerLineIndex;
        private final int dataStartIndex;
        private final Map<String, Integer> fieldPositions;
        private final double confidence;

        public HeaderDetectionResult(List<String> headers, int headerLineIndex, int dataStartIndex, 
                                   Map<String, Integer> fieldPositions, double confidence) {
            this.headers = headers;
            this.headerLineIndex = headerLineIndex;
            this.dataStartIndex = dataStartIndex;
            this.fieldPositions = fieldPositions;
            this.confidence = confidence;
        }

        public List<String> getHeaders() { return headers; }
        public int getHeaderLineIndex() { return headerLineIndex; }
        public int getDataStartIndex() { return dataStartIndex; }
        public Map<String, Integer> getFieldPositions() { return fieldPositions; }
        public double getConfidence() { return confidence; }
    }

    /**
     * Phase 1: Enhanced header detection that scans for actual PDF headers before parsing transactions
     */
    private HeaderDetectionResult detectHeaders(String[] lines) {
        System.out.println("\n🏷️ ========== PHASE 1: ENHANCED HEADER DETECTION ========== 🏷️");

        for (int i = 0; i < Math.min(lines.length, 50); i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;

            // Skip lines that are too long to be headers (paragraphs/disclaimers)
            if (line.length() > 200) {
                continue;
            }

            System.out.println(String.format("📍 Scanning line %3d: %s", i, line));

            // Check if this line contains header-like terms
            String lowerLine = line.toLowerCase();
            if (containsHeaderTerms(lowerLine)) {
                System.out.println("    🎯 Header candidate found - analyzing structure...");

                // Try different splitting strategies to parse columns
                HeaderDetectionResult result = parseHeaderLine(line, i, lines);
                if (result != null && result.getConfidence() > 0.7) {
                    System.out.println("    ✅ High-confidence header detected:");
                    System.out.println("        🏷️  Headers: " + result.getHeaders());
                    System.out.println("        📍 Header line: " + result.getHeaderLineIndex());
                    System.out.println("        📊 Data starts: " + result.getDataStartIndex());
                    System.out.println("        📊 Confidence: " + String.format("%.2f", result.getConfidence()));
                    return result;
                }
            }
        }

        System.out.println("❌ No high-confidence headers found, will use transaction-based approach");
        return null;
    }

    /**
     * Parse a header line and determine column structure
     */
    private HeaderDetectionResult parseHeaderLine(String line, int lineIndex, String[] allLines) {
        // Real bank statement headers have at most ~15 columns
        final int MAX_HEADER_COLUMNS = 15;

        // Try multiple splitting strategies
        String[][] splitStrategies = {
            line.split("\\s{2,}"),  // Multiple spaces (most common)
            line.split("\\t"),      // Tab separated
            line.split("\\s+"),     // Single or multiple spaces
            line.split("\\|"),      // Pipe separated
        };

        for (int strategyIndex = 0; strategyIndex < splitStrategies.length; strategyIndex++) {
            String[] parts = splitStrategies[strategyIndex];

            if (parts.length >= 3) { // Need at least 3 columns for valid header
                System.out.println(String.format("    📊 Strategy %d: Found %d columns: %s",
                    strategyIndex + 1, parts.length, Arrays.toString(parts)));

                // Reject if too many columns — likely a sentence split by spaces, not a header
                if (parts.length > MAX_HEADER_COLUMNS) {
                    System.out.println(String.format("    ❌ Too many columns (%d > %d) — skipping (likely a sentence, not a header)",
                        parts.length, MAX_HEADER_COLUMNS));
                    continue;
                }

                // Clean and validate headers
                List<String> cleanHeaders = new ArrayList<>();
                for (String part : parts) {
                    String cleanHeader = part.trim();
                    if (!cleanHeader.isEmpty()) {
                        cleanHeaders.add(cleanHeader);
                    }
                }

                if (cleanHeaders.size() >= 3 && cleanHeaders.size() <= MAX_HEADER_COLUMNS) {
                    // Calculate confidence based on header quality
                    double confidence = calculateHeaderConfidence(cleanHeaders);

                    // Find where data starts after this header
                    int dataStartIndex = findDataStartIndex(lineIndex, allLines);

                    // Map field positions
                    Map<String, Integer> fieldPositions = mapFieldPositions(cleanHeaders);

                    System.out.println(String.format("        📊 Confidence: %.2f", confidence));
                    System.out.println(String.format("        📍 Data starts at line: %d", dataStartIndex));

                    return new HeaderDetectionResult(cleanHeaders, lineIndex, dataStartIndex,
                                                   fieldPositions, confidence);
                }
            }
        }

        return null;
    }

    /**
     * Calculate confidence score for detected headers based on field recognition
     */
    private double calculateHeaderConfidence(List<String> headers) {
        double score = 0.0;
        int totalHeaders = headers.size();
        int recognizedCount = 0;

        for (String header : headers) {
            String lowerHeader = header.toLowerCase();

            // Date fields (high confidence)
            if (lowerHeader.contains("date") || lowerHeader.contains("txn") ||
                lowerHeader.contains("transaction date")) {
                score += 0.3;
                recognizedCount++;
            }
            // Description fields (high confidence)
            else if (lowerHeader.contains("description") || lowerHeader.contains("narration") ||
                     lowerHeader.contains("particular") || lowerHeader.contains("details") ||
                     lowerHeader.contains("remarks")) {
                score += 0.25;
                recognizedCount++;
            }
            // Amount fields (medium confidence)
            else if (lowerHeader.contains("amount") || lowerHeader.contains("debit") ||
                     lowerHeader.contains("credit") || lowerHeader.contains("balance")) {
                score += 0.2;
                recognizedCount++;
            }
            // Other banking terms (low confidence)
            else if (lowerHeader.contains("ref") || lowerHeader.contains("cheque") ||
                     lowerHeader.contains("type") || lowerHeader.contains("mode")) {
                score += 0.1;
                recognizedCount++;
            }
        }

        // Penalize when most columns are unrecognized (likely a sentence, not a header)
        // A real header row should have at least 40% of its columns recognized as banking terms
        double recognitionRatio = totalHeaders > 0 ? (double) recognizedCount / totalHeaders : 0;
        if (recognitionRatio < 0.4) {
            score *= recognitionRatio; // Heavily penalize low recognition ratio
        }

        // Normalize and ensure within bounds
        return Math.min(1.0, score);
    }

    /**
     * Find where transaction data starts after the header line
     */
    private int findDataStartIndex(int headerLineIndex, String[] lines) {
        // Look for the first line after header that looks like transaction data
        for (int i = headerLineIndex + 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            
            // If line matches transaction pattern, this is where data starts
            if (PatternCache.HDFC_CREDIT_CARD.matcher(line).find() ||
                PatternCache.TRANSACTION_WITH_TIME.matcher(line).find() || 
                PatternCache.TRANSACTION_BASIC.matcher(line).find()) {
                return i;
            }
        }
        
        // Default: data starts right after header
        return headerLineIndex + 1;
    }

    /**
     * Map detected headers to field positions for column mapping
     */
    private Map<String, Integer> mapFieldPositions(List<String> headers) {
        Map<String, Integer> positions = new HashMap<>();
        
        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i).toLowerCase();
            
            // Map common field types
            if (header.contains("date")) {
                positions.put("transactionDate", i);
            } else if (header.contains("description") || header.contains("narration") ||
                      header.contains("particular") || header.contains("details")) {
                positions.put("description", i);
            } else if (header.contains("debit") && !header.contains("credit")) {
                positions.put("debitAmount", i);
            } else if (header.contains("credit") && !header.contains("debit")) {
                positions.put("creditAmount", i);
            } else if (header.contains("amount") && !header.contains("balance")) {
                positions.put("amount", i);
            } else if (header.contains("balance")) {
                positions.put("balance", i);
            }
        }
        
        return positions;
    }

    /**
     * Analyzes the extracted PDF text to identify transaction data structure and prepare it for column mapping.
     * This method is crucial for enabling universal PDF support - it attempts to understand any bank's PDF format
     * by looking for transaction patterns and header structures.
     *
     * The analysis follows a HEADER-FIRST approach:
     * Phase 1: Enhanced header detection to identify column structure
     * Phase 2: Position-based transaction parsing using detected headers
     * Phase 3: Fallback to pattern-based detection if headers not found
     *
     * @param text The complete text extracted from the PDF document
     * @param fileName The original PDF filename for reference
     * @return PDFPreviewDTO containing structured data ready for frontend column mapping interface
     */
    private PDFPreviewDTO analyzePDFText(String text, String fileName, boolean isPreview, MultipartFile file, String password) {
        System.out.println("\n🔍 ========== MEMORY-OPTIMIZED PDF ANALYSIS ========== 🔍");
        System.out.println("📄 File: " + fileName);
        System.out.println("📊 Total text length: " + text.length() + " characters");

        // Split the complete PDF text into individual lines for line-by-line analysis
        String[] lines = text.split("\n");
        System.out.println("📋 Total lines in PDF: " + lines.length);
        System.out.println("🔍 PDF PARSING PROGRESS TRACKING - Processing for " + (isPreview ? "PREVIEW" : "FULL PARSING"));
        
        // Log sample lines for debugging (reduced logging for performance)
        if (lines.length > 0) {
            System.out.println("📖 First line: " + (lines[0].length() > 100 ? lines[0].substring(0, 100) + "..." : lines[0]));
            if (lines.length > 1) {
                System.out.println("📖 Last line: " + (lines[lines.length-1].length() > 100 ? lines[lines.length-1].substring(0, 100) + "..." : lines[lines.length-1]));
            }
        }

        // Initialize data structures to hold our analysis results
        List<List<String>> previewRows = new ArrayList<>();      // Structured data rows for preview
        List<String> headers = new ArrayList<>();                // Detected column headers
        Map<String, PDFPreviewDTO.FieldSuggestion> fieldSuggestions = new HashMap<>(); // AI-suggested field mappings
        List<Integer> suggestedHeaderRows = new ArrayList<>();   // Line numbers where headers were found

        // HEADER-FIRST STRATEGY: Try to detect actual PDF headers before parsing transactions
        HeaderDetectionResult headerResult = detectHeaders(lines);
        
        if (headerResult != null) {
            // SUCCESS: Headers detected - use position-based parsing
            System.out.println("\n✅ ========== USING HEADER-BASED PARSING ========== ✅");
            headers = headerResult.getHeaders();
            suggestedHeaderRows.add(headerResult.getHeaderLineIndex());

            // Parse transactions using header-guided approach
            parseTransactionsWithHeaders(lines, headerResult, previewRows, isPreview);

            // Generate field suggestions based on detected headers
            fieldSuggestions = generateFieldSuggestionsFromHeaders(headerResult);

            // If header-based parsing found 0 transactions, fall back to pattern-based parsing
            if (previewRows.isEmpty()) {
                System.out.println("\n⚠️ ========== HEADER-BASED PARSING FOUND 0 TRANSACTIONS, FALLING BACK TO PATTERN-BASED ========== ⚠️");
                headers.clear();
                suggestedHeaderRows.clear();
                fieldSuggestions.clear();
                parseTransactionsWithPatterns(lines, headers, previewRows, suggestedHeaderRows, isPreview);
                fieldSuggestions = generateBasicFieldSuggestions(headers);
            }

        } else {
            // FALLBACK: No headers found - use original transaction-pattern approach
            System.out.println("\n⚠️ ========== FALLBACK TO TRANSACTION-PATTERN PARSING ========== ⚠️");
            parseTransactionsWithPatterns(lines, headers, previewRows, suggestedHeaderRows, isPreview);

            // Generate basic field suggestions
            fieldSuggestions = generateBasicFieldSuggestions(headers);
        }

        // AI VISION FALLBACK: If regex parsing found too few transactions, use Ollama Vision
        if (previewRows.size() < ollamaVisionParserService.getMinTransactionsThreshold()
                && ollamaVisionParserService.isAvailable() && file != null) {
            System.out.println("\n[AI VISION FALLBACK] Regex parsing found only " + previewRows.size() +
                    " transactions. Invoking Ollama Vision...");
            try {
                OllamaVisionParserService.ExtractionResult aiResult =
                        ollamaVisionParserService.extractFromPDF(file, password);

                if (aiResult != null && aiResult.getTotalExtracted() > 0
                        && aiResult.getTotalExtracted() >= previewRows.size()) {
                    System.out.println("[AI VISION FALLBACK] Ollama extracted " + aiResult.getTotalExtracted() +
                            " transactions (vs " + previewRows.size() + " from regex). Using AI results.");

                    previewRows.clear();
                    headers.clear();
                    suggestedHeaderRows.clear();

                    headers.addAll(Arrays.asList("Date", "Description", "Amount", "Type"));

                    for (OllamaVisionParserService.TransactionRow row : aiResult.getTransactions()) {
                        List<String> previewRow = new ArrayList<>();
                        previewRow.add(row.getDate());
                        previewRow.add(row.getDescription());
                        previewRow.add(row.getAmount());
                        previewRow.add(row.getType());
                        previewRows.add(previewRow);
                    }

                    fieldSuggestions = generateAIFieldSuggestions();
                } else {
                    System.out.println("[AI VISION FALLBACK] Ollama did not improve results. Keeping regex output.");
                }
            } catch (Exception e) {
                System.out.println("[AI VISION FALLBACK] Failed: " + e.getMessage() +
                        ". Keeping regex output of " + previewRows.size() + " transactions.");
            }
        }

        // Build final preview DTO with the parsed results
        return buildPreviewDTO(fileName, headers, previewRows, suggestedHeaderRows, fieldSuggestions, text);
    }

    /**
     * Build the final preview DTO
     */
    private PDFPreviewDTO buildPreviewDTO(String fileName, List<String> headers, 
                                        List<List<String>> previewRows, 
                                        List<Integer> suggestedHeaderRows,
                                        Map<String, PDFPreviewDTO.FieldSuggestion> fieldSuggestions, 
                                        String text) {
        System.out.println("\n🔍 BUILDING FINAL PREVIEW DTO");
        System.out.println("📊 FINAL PDF PARSING SUMMARY:");
        System.out.println(String.format("    📄 File name: %s", fileName));
        System.out.println(String.format("    📋 Total headers detected: %d", headers.size()));
        System.out.println(String.format("    🔍 Total transaction rows found: %d", previewRows.size()));
        System.out.println(String.format("    📊 Total columns: %d", headers.size()));
        System.out.println(String.format("    🎯 Suggested header rows: %d", suggestedHeaderRows.size()));
        System.out.println(String.format("    🧠 Field suggestions generated: %d", fieldSuggestions.size()));
        
        return PDFPreviewDTO.builder()
                .fileName(fileName)
                .headers(headers)
                .previewRows(previewRows)
                .totalRows(previewRows.size())
                .totalColumns(headers.size())
                .suggestedHeaderRows(suggestedHeaderRows)
                .fieldSuggestions(fieldSuggestions)
                .extractedText(text)
                .passwordRequired(false)
                .build();
    }


    /**
     * Generate field suggestions for AI-extracted data (fixed 4-column structure).
     */
    private Map<String, PDFPreviewDTO.FieldSuggestion> generateAIFieldSuggestions() {
        Map<String, PDFPreviewDTO.FieldSuggestion> suggestions = new HashMap<>();
        suggestions.put("transactionDate", PDFPreviewDTO.FieldSuggestion.builder()
                .fieldName("transactionDate").columnIndex(0).confidence(0.95)
                .reason("AI-extracted date column").build());
        suggestions.put("description", PDFPreviewDTO.FieldSuggestion.builder()
                .fieldName("description").columnIndex(1).confidence(0.95)
                .reason("AI-extracted description column").build());
        suggestions.put("amount", PDFPreviewDTO.FieldSuggestion.builder()
                .fieldName("amount").columnIndex(2).confidence(0.95)
                .reason("AI-extracted amount column").build());
        suggestions.put("transactionType", PDFPreviewDTO.FieldSuggestion.builder()
                .fieldName("transactionType").columnIndex(3).confidence(0.95)
                .reason("AI-extracted transaction type (DR/CR)").build());
        return suggestions;
    }

    /**
     * Generate field suggestions based on detected headers
     */
    private Map<String, PDFPreviewDTO.FieldSuggestion> generateFieldSuggestionsFromHeaders(HeaderDetectionResult headerResult) {
        Map<String, PDFPreviewDTO.FieldSuggestion> suggestions = new HashMap<>();
        
        Map<String, Integer> positions = headerResult.getFieldPositions();
        for (Map.Entry<String, Integer> entry : positions.entrySet()) {
            suggestions.put(entry.getKey(), 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName(entry.getKey())
                    .columnIndex(entry.getValue())
                    .confidence(0.9)
                    .reason("Header-based detection")
                    .build());
        }
        
        return suggestions;
    }

    /**
     * Generate basic field suggestions for fallback mode
     */
    private Map<String, PDFPreviewDTO.FieldSuggestion> generateBasicFieldSuggestions(List<String> headers) {
        Map<String, PDFPreviewDTO.FieldSuggestion> suggestions = new HashMap<>();
        
        if (headers.size() >= 3) {
            suggestions.put("transactionDate", 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName("transactionDate")
                    .columnIndex(0)
                    .confidence(0.8)
                    .reason("Pattern-based detection")
                    .build());
            suggestions.put("description", 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName("description")
                    .columnIndex(1)
                    .confidence(0.7)
                    .reason("Pattern-based detection")
                    .build());
            suggestions.put("amount", 
                PDFPreviewDTO.FieldSuggestion.builder()
                    .fieldName("amount")
                    .columnIndex(2)
                    .confidence(0.7)
                    .reason("Pattern-based detection")
                    .build());
        }
        
        return suggestions;
    }

    /**
     * Parse transactions using header-guided approach when headers are detected
     */
    private void parseTransactionsWithHeaders(String[] lines, HeaderDetectionResult headerResult, 
                                            List<List<String>> previewRows, boolean isPreview) {
        System.out.println("\n📊 ========== HEADER-GUIDED TRANSACTION PARSING ========== 📊");
        
        int dataStartIndex = headerResult.getDataStartIndex();
        List<String> headers = headerResult.getHeaders();
        int transactionCount = 0;
        
        // Parse transactions starting from the data section
        System.out.println("🔍 HEADER-BASED PARSING: Processing from line " + dataStartIndex + " to " + lines.length + " (total: " + (lines.length - dataStartIndex) + " lines)");
        int processedLines = 0;
        int skippedEmptyLines = 0;
        int failedParsingLines = 0;
        
        for (int i = dataStartIndex; i < lines.length; i++) {
            processedLines++;
            String line = lines[i].trim();
            if (line.isEmpty()) {
                skippedEmptyLines++;
                continue;
            }
            
            System.out.println(String.format("📍 Parsing data line %3d: %s", i, line));
            
            // Try the same splitting strategies used for headers
            String[][] splitStrategies = {
                line.split("\\s{2,}"),  // Multiple spaces (most common)
                line.split("\\t"),      // Tab separated
                line.split("\\s+"),     // Single or multiple spaces
            };
            
            for (String[] parts : splitStrategies) {
                if (parts.length >= headers.size() - 1) { // Allow some flexibility in column count
                    List<String> row = new ArrayList<>();
                    
                    // Extract data according to header structure
                    for (int j = 0; j < Math.min(parts.length, headers.size()); j++) {
                        row.add(parts[j].trim());
                    }
                    
                    // Validate that this looks like transaction data
                    if (isValidTransactionRow(row, line)) {
                        previewRows.add(row);
                        transactionCount++;
                        System.out.println(String.format("    ✅ Transaction %d: %s", transactionCount, row));
                        
                        if (isPreview && transactionCount >= 10) break; // Limit preview data
                    } else {
                        failedParsingLines++;
                        System.out.println(String.format("    ❌ Failed validation for line %d: %s", i, line));
                    }
                    break; // Found valid parsing, move to next line
                }
            }
        }
        
        System.out.println("📊 HEADER-BASED PARSING SUMMARY:");
        System.out.println(String.format("    📋 Total lines processed: %d", processedLines));
        System.out.println(String.format("    ⚪ Empty lines skipped: %d", skippedEmptyLines));
        System.out.println(String.format("    ❌ Lines failed parsing: %d", failedParsingLines));
        System.out.println(String.format("    ✅ Valid transactions found: %d", transactionCount));
        System.out.println(String.format("    📈 Success rate: %.1f%%", processedLines > 0 ? (transactionCount * 100.0 / processedLines) : 0));
        System.out.println("✅ Header-guided parsing completed: " + transactionCount + " transactions found");
    }

    /**
     * Fallback to pattern-based parsing when headers are not detected
     */
    private void parseTransactionsWithPatterns(String[] lines, List<String> headers, 
                                             List<List<String>> previewRows, 
                                             List<Integer> suggestedHeaderRows, boolean isPreview) {
        System.out.println("\n🔍 ========== PATTERN-BASED TRANSACTION PARSING (FALLBACK) ========== 🔍");
        System.out.println("🔍 PATTERN-BASED PARSING: Processing ALL " + lines.length + " lines for " + (isPreview ? "PREVIEW" : "FULL PARSING"));
        
        int transactionCount = 0;
        int processedLines = 0;
        int skippedEmptyLines = 0;
        int patternMatchedLines = 0;
        
        // Scan through ALL lines to find transaction patterns
        for (int i = 0; i < lines.length; i++) {
            processedLines++;
            String line = lines[i].trim();
            if (line.isEmpty()) {
                skippedEmptyLines++;
                continue;
            }

            System.out.println(String.format("📍 Line %3d: %s", i, line));

            // Try to parse as transaction using regex patterns
            if (parseTransactionLine(line, headers, previewRows, suggestedHeaderRows, i)) {
                transactionCount++;
                patternMatchedLines++;
                System.out.println(String.format("    ✅ Pattern matched transaction %d at line %d", transactionCount, i));
                if (isPreview && transactionCount >= 10) break; // Limit preview data
            }
        }
        
        System.out.println("📊 PATTERN-BASED PARSING SUMMARY:");
        System.out.println(String.format("    📋 Total lines processed: %d", processedLines));
        System.out.println(String.format("    ⚪ Empty lines skipped: %d", skippedEmptyLines));
        System.out.println(String.format("    🎯 Pattern matched lines: %d", patternMatchedLines));
        System.out.println(String.format("    ✅ Valid transactions found: %d", transactionCount));
        System.out.println(String.format("    📈 Success rate: %.1f%%", processedLines > 0 ? (transactionCount * 100.0 / processedLines) : 0));
        System.out.println("✅ Pattern-based parsing completed: " + transactionCount + " transactions found");
    }

    /**
     * Parse a single line as a transaction using regex patterns
     */
    private boolean parseTransactionLine(String line, List<String> headers, List<List<String>> previewRows,
                                       List<Integer> suggestedHeaderRows, int lineIndex) {
        
        // Skip obvious summary/header rows
        if (isSummaryOrHeaderRow(line)) {
            return false;
        }
        
        // Try HDFC Credit Card pattern first (most specific)
        Matcher hdfcMatcher = PatternCache.HDFC_CREDIT_CARD.matcher(line);
        if (hdfcMatcher.find()) {
            System.out.println("    ✅ HDFC CREDIT CARD TRANSACTION MATCH:");

            // Extract components
            String dateStr = hdfcMatcher.group(1);
            String timeStr = hdfcMatcher.group(2);
            String description = hdfcMatcher.group(3).trim();
            String baseNeuCoins = hdfcMatcher.group(4); // May be null
            String amountStr = hdfcMatcher.group(5);
            String crDr = hdfcMatcher.group(6);

            // Clean amount (remove commas)
            String cleanAmount = amountStr.replace(",", "");
            
            // Create transaction row
            List<String> row = new ArrayList<>();
            row.add(dateStr + " " + timeStr);
            row.add(description);
            row.add(cleanAmount);
            row.add(crDr != null ? crDr : "");

            previewRows.add(row);
            System.out.println("        📊 Parsed: Date=" + dateStr + " " + timeStr + ", Desc=" + description + ", Amount=" + cleanAmount);

            // Create headers if this is first transaction
            if (headers.isEmpty()) {
                headers.addAll(Arrays.asList("Date", "Description", "Amount", "Type"));
                suggestedHeaderRows.add(lineIndex);
            }

            return true;
        }
        
        // Try enhanced pattern (with time)
        Matcher matcherWithTime = PatternCache.TRANSACTION_WITH_TIME.matcher(line);
        if (matcherWithTime.find()) {
            System.out.println("    ✅ ENHANCED TRANSACTION MATCH (with time):");

            // Extract components
            String dateStr = matcherWithTime.group(1);
            String timeStr = matcherWithTime.group(2);
            String description = matcherWithTime.group(3).trim();
            String amountStr = matcherWithTime.group(4).replace(",", "");
            String crDr = matcherWithTime.group(5);

            // Create transaction row
            List<String> row = new ArrayList<>();
            row.add(dateStr + " " + timeStr);
            row.add(description);
            row.add(amountStr);
            row.add(crDr != null ? crDr : "");

            previewRows.add(row);

            // Create headers if this is first transaction
            if (headers.isEmpty()) {
                headers.addAll(Arrays.asList("Date", "Description", "Amount", "Type"));
                suggestedHeaderRows.add(lineIndex);
            }

            return true;
        }

        // Try SBI Card pattern (DD Mon YY format, e.g., "12 Nov 25 DIRECT DEBIT PAYMENT(ACH) 13,483.82 C")
        Matcher sbiMatcher = PatternCache.SBI_CARD.matcher(line);
        if (sbiMatcher.find()) {
            System.out.println("    ✅ SBI CARD TRANSACTION MATCH:");

            String day = sbiMatcher.group(1);
            String month = sbiMatcher.group(2);
            String year = sbiMatcher.group(3);
            String dateStr = day + " " + month + " " + year;
            String description = sbiMatcher.group(4).trim();
            String amountStr = sbiMatcher.group(5).replace(",", "");
            String crDr = sbiMatcher.group(6);

            // Map C/D to CR/DR
            String type = "";
            if (crDr != null) {
                type = crDr.equalsIgnoreCase("C") ? "CR" : "DR";
            }

            List<String> row = new ArrayList<>();
            row.add(dateStr);
            row.add(description);
            row.add(amountStr);
            row.add(type);

            previewRows.add(row);
            System.out.println("        📊 Parsed: Date=" + dateStr + ", Desc=" + description + ", Amount=" + amountStr + ", Type=" + type);

            if (headers.isEmpty()) {
                headers.addAll(Arrays.asList("Date", "Description", "Amount", "Type"));
                suggestedHeaderRows.add(lineIndex);
            }

            return true;
        }

        // Try basic pattern (without time)
        Matcher matcher = PatternCache.TRANSACTION_BASIC.matcher(line);
        if (matcher.find()) {
            String dateStr = matcher.group(1);
            String description = matcher.group(2).trim();
            String amountStr = matcher.group(3).replace(",", "");
            String crDr = matcher.group(4);

            List<String> row = new ArrayList<>();
            row.add(dateStr);
            row.add(description);
            row.add(amountStr);
            row.add(crDr != null ? crDr : "");

            previewRows.add(row);

            if (headers.isEmpty()) {
                headers.addAll(Arrays.asList("Date", "Description", "Amount", "Type"));
                suggestedHeaderRows.add(lineIndex);
            }

            return true;
        }

        return false;
    }

    /**
     * Check if a line is a summary row or header that should be skipped
     */
    private boolean isSummaryOrHeaderRow(String line) {
        String lowerLine = line.toLowerCase();
        String trimmedLine = line.trim();
        
        // Skip obvious statement summary information
        if (lowerLine.contains("payment due date") || 
            lowerLine.contains("total dues") ||
            lowerLine.contains("minimum amount due") ||
            lowerLine.contains("credit limit") ||
            lowerLine.contains("opening balance") ||
            lowerLine.contains("domestic transactions") ||
            lowerLine.contains("mohdazhar qadri")) {
            return true;
        }
        
        // Skip rows that are just numbers (balance summaries)
        if (trimmedLine.matches("^[\\d\\s,.-]+$")) {
            return true;
        }
        
        // Skip very short lines that don't look like transactions
        if (trimmedLine.length() < 10) {
            return true;
        }
        
        // SPECIFIC FIX: Skip the Payment Due Date summary line pattern
        // Pattern: "21/09/2025 40,636.00 2,040.00" (Date + Large Amount + Another Amount)
        if (trimmedLine.matches("\\d{2}[/-]\\d{2}[/-]\\d{4}\\s+\\d+(?:,\\d{3})*(?:\\.\\d{2})?\\s+\\d+(?:,\\d{3})*(?:\\.\\d{2})?$")) {
            System.out.println("    🚫 SKIPPING Payment Due Date summary line: " + trimmedLine);
            return true;
        }
        
        return false;
    }
    
    /**
     * Validate if a parsed transaction row looks like a real transaction
     */
    private boolean isValidTransactionRow(List<String> row, String originalLine) {
        if (row.size() < 2) return false;
        
        // Check if first column might be a date (supports DD/MM/YYYY and DD Mon YY formats)
        String firstCol = row.get(0);
        if (!firstCol.matches("\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}.*") &&
            !firstCol.matches("(?i)\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\s+\\d{2,4}.*")) {
            return false;
        }
        
        // Ensure we have a meaningful description (not just amounts)
        if (row.size() > 1) {
            String description = row.get(1);
            
            // Valid transaction descriptions should contain meaningful content
            // UPI transactions, merchant names, or other transaction details
            if (description.trim().length() < 3) {
                return false;
            }
            
            // Check for transaction-like patterns
            String descLower = description.toLowerCase();
            boolean hasTransactionPattern = 
                descLower.contains("upi-") ||
                descLower.contains("tele transfer") ||
                descLower.contains("ltd") ||
                descLower.contains("credit") ||
                descLower.matches(".*[a-z]{3,}.*"); // At least some alphabetic content
            
            if (!hasTransactionPattern) {
                System.out.println("    🚫 REJECTING row with weak description: " + description);
                return false;
            }
        }
        
        // Check if any column contains amount-like data
        for (String col : row) {
            if (col.matches("\\d+\\.\\d{2}") || col.matches("\\d{1,3}(,\\d{3})*\\.\\d{2}")) {
                return true;
            }
        }
        
        return false;
    }
    
    private boolean containsHeaderTerms(String line) {
        return PatternCache.HEADER_TERMS.matcher(line).find();
    }

    private TransactionDTO buildNeoCoinsTransactionFromParsedData(String dateStr, String description, 
                                                                  String baseNeuCoins, String amountStr, 
                                                                  String fileName, LocalDateTime transactionDateTime) {
        try {
            BigDecimal amount = new BigDecimal(amountStr);
            System.out.println("            ✅ Neo Coins Amount parsed: " + amount);

            // For Neo Coins transactions, determine type based on amount and description
            boolean isCredit = amount.compareTo(BigDecimal.ZERO) > 0;
            System.out.println("            🔄 Neo Coins Transaction type analysis:");
            System.out.println("                📝 Description: '" + description + "'");
            System.out.println("                🪙 Base Neu Coins: '" + baseNeuCoins + "'");
            System.out.println("                💰 Amount: " + amount);
            System.out.println("                💰 Is credit: " + isCredit);
            System.out.println("                💳 Is debit: " + !isCredit);

            TransactionDTO.TransactionDTOBuilder builder = TransactionDTO.builder()
                    .transactionDateTime(transactionDateTime)
                    .description(description)
                    .isExpense(!isCredit)
                    .isIncome(isCredit)
                    .transactionSource(fileName);

            if (isCredit) {
                builder.creditAmount(amount.abs());
                System.out.println("            ✅ Set as CREDIT Neo Coins transaction: " + amount.abs());
            } else {
                builder.debitAmount(amount.abs());
                System.out.println("            ✅ Set as DEBIT Neo Coins transaction: " + amount.abs());
            }

            TransactionDTO transaction = builder.build();
            System.out.println("            🎯 NEO COINS TRANSACTION BUILT SUCCESSFULLY:");
            System.out.println("                📅 Date: " + transaction.getTransactionDateTime());
            System.out.println("                📝 Description: '" + transaction.getDescription());
            System.out.println("                🪙 Base Neu Coins: '" + baseNeuCoins + "'");
            System.out.println("                💰 Debit: " + transaction.getDebitAmount());
            System.out.println("                💳 Credit: " + transaction.getCreditAmount());
            System.out.println("                🏷️  Is Expense: " + transaction.getIsExpense());
            System.out.println("                🏷️  Is Income: " + transaction.getIsIncome());
            System.out.println("                📄 Source: " + transaction.getTransactionSource());
            System.out.println("            🔍 ========== NEO COINS LINE PARSING SUCCESS ========== 🔍");

            return transaction;

        } catch (Exception e) {
            System.out.println("            ❌ EXCEPTION during Neo Coins transaction building:");
            System.out.println("                🔍 Exception type: " + e.getClass().getSimpleName());
            System.out.println("                📝 Exception message: " + e.getMessage());
            System.out.println("            🔍 ========== NEO COINS LINE PARSING FAILED ========== 🔍");
            return null;
        }
    }

    /**
     * Convert PDFPreviewDTO to List<TransactionDTO> using the same successful parsing approach
     * This allows us to reuse the working preview logic for actual transaction parsing
     */
    private List<TransactionDTO> convertPreviewToTransactions(PDFPreviewDTO preview) {
        System.out.println("\n🔄 ========== CONVERTING PREVIEW TO TRANSACTIONS ========== 🔄");
        System.out.println("📊 Preview has " + preview.getTotalRows() + " transaction rows");
        System.out.println("🗂️ Headers: " + preview.getHeaders());

        List<TransactionDTO> transactions = new ArrayList<>();
        List<List<String>> previewRows = preview.getPreviewRows();

        for (int i = 0; i < previewRows.size(); i++) {
            List<String> row = previewRows.get(i);
            System.out.println("🔍 Processing row " + (i + 1) + ": " + row);

            try {
                TransactionDTO transaction = convertRowToTransaction(row, preview.getHeaders(), preview.getFileName());
                if (transaction != null) {
                    transactions.add(transaction);
                    System.out.println("✅ Converted transaction: " + transaction.getDescription());
                } else {
                    System.out.println("❌ Failed to convert row to transaction");
                }
            } catch (Exception e) {
                System.out.println("❌ Exception converting row " + (i + 1) + ": " + e.getMessage());
            }
        }

        System.out.println("🎯 Conversion completed: " + transactions.size() + " transactions created");
        return transactions;
    }

    /**
     * Convert PDFPreviewDTO to List<TransactionDTO> with column mapping applied
     */
    private List<TransactionDTO> convertPreviewToTransactionsWithMapping(PDFPreviewDTO preview, ColumnMappingDTO columnMapping) {
        System.out.println("\n🔄 ========== CONVERTING PREVIEW TO TRANSACTIONS WITH MAPPING ========== 🔄");
        System.out.println("📊 Preview has " + preview.getTotalRows() + " transaction rows");
        System.out.println("🗂️ Headers: " + preview.getHeaders());
        System.out.println("🗂️ Column mapping: " + columnMapping.getFieldMappings());

        List<TransactionDTO> transactions = new ArrayList<>();
        List<List<String>> previewRows = preview.getPreviewRows();

        for (int i = 0; i < previewRows.size(); i++) {
            List<String> row = previewRows.get(i);
            System.out.println("🔍 Processing row " + (i + 1) + " with mapping: " + row);

            try {
                TransactionDTO transaction = convertRowToTransactionWithMapping(row, columnMapping, preview.getFileName());
                if (transaction != null) {
                    transactions.add(transaction);
                    System.out.println("✅ Converted transaction with mapping: " + transaction.getDescription());
                } else {
                    System.out.println("❌ Failed to convert row to transaction with mapping");
                }
            } catch (Exception e) {
                System.out.println("❌ Exception converting row " + (i + 1) + " with mapping: " + e.getMessage());
            }
        }

        System.out.println("🎯 Mapping conversion completed: " + transactions.size() + " transactions created");
        return transactions;
    }

    /**
     * Convert a single preview row to TransactionDTO (without column mapping)
     */
    private TransactionDTO convertRowToTransaction(List<String> row, List<String> headers, String fileName) {
        if (row.size() < 3) {
            System.out.println("❌ Row has insufficient columns: " + row.size());
            return null;
        }

        try {
            // Use same logic as the preview parsing to determine column structure
            String dateTimeText = row.get(0); // First column is usually date/datetime
            String description = row.size() > 1 ? row.get(1) : ""; // Second column is usually description
            String amountText = row.size() > 2 ? row.get(2) : ""; // Third column is usually amount
            String transactionType = row.size() > 3 ? row.get(3) : ""; // Fourth column might be CR/DR

            // Parse the datetime using the same method
            LocalDateTime transactionDateTime = parseDateTimeFromString(dateTimeText, null);
            if (transactionDateTime == null) {
                System.out.println("❌ Failed to parse datetime: " + dateTimeText);
                return null;
            }

            // Parse amount
            BigDecimal amount = parseAmountFromColumn(amountText);
            if (amount == null) {
                System.out.println("❌ Failed to parse amount: " + amountText);
                return null;
            }

            // Determine transaction type
            boolean isCredit = determineTransactionType(transactionType, description);

            TransactionDTO.TransactionDTOBuilder builder = TransactionDTO.builder()
                    .transactionDateTime(transactionDateTime)
                    .description(description.trim())
                    .isExpense(!isCredit)
                    .isIncome(isCredit)
                    .transactionSource(fileName);

            if (isCredit) {
                builder.creditAmount(amount);
            } else {
                builder.debitAmount(amount);
            }

            return builder.build();

        } catch (Exception e) {
            System.out.println("❌ Exception converting row: " + e.getMessage());
            return null;
        }
    }

    /**
     * Convert a single preview row to TransactionDTO using column mapping
     */
    private TransactionDTO convertRowToTransactionWithMapping(List<String> row, ColumnMappingDTO columnMapping, String fileName) {
        if (row.isEmpty()) {
            return null;
        }

        try {
            String[] columns = row.toArray(new String[0]);
            return parseTransactionRowWithMapping(String.join(" ", row), columnMapping, fileName, 0);
        } catch (Exception e) {
            System.out.println("❌ Exception converting row with mapping: " + e.getMessage());
            return null;
        }
    }
}

