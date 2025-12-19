package com.personal.personalfinance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ColumnMappingDTO {
    
    private Long id;
    private String templateName;
    private String description;
    private Map<String, Integer> fieldMappings;
    private Map<String, String> dateFormats;
    private Integer headerRowIndex;
    private Integer dataStartRowIndex;
    private Boolean isGlobalTemplate;
    private Boolean isActive;
    private Boolean saveAsTemplate; // Flag to indicate user wants to save as template
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // Account information
    private Long accountId;
    private String accountName;
    private String accountNumber;

    // PDF password for protected files
    private String pdfPassword;
    
    // Helper method to check if mapping is complete
    public boolean isComplete() {
        if (fieldMappings == null) return false;

        boolean hasDate = fieldMappings.containsKey("transactionDate");
        boolean hasDescription = fieldMappings.containsKey("description");

        // Support two amount mapping approaches:
        // 1. Separate debit/credit columns (traditional Excel approach)
        // 2. Unified amount + transaction type (modern PDF approach)
        boolean hasSeparateAmounts = fieldMappings.containsKey("debitAmount") ||
                                   fieldMappings.containsKey("creditAmount");
        boolean hasUnifiedAmount = fieldMappings.containsKey("amount") && 
                                 fieldMappings.containsKey("transactionType");

        boolean hasAmount = hasSeparateAmounts || hasUnifiedAmount;

        System.out.println("🔍 ColumnMapping completeness check:");
        System.out.println("    📅 Has date: " + hasDate);
        System.out.println("    📝 Has description: " + hasDescription);
        System.out.println("    💸 Has separate amounts: " + hasSeparateAmounts);
        System.out.println("    💰 Has unified amount: " + hasUnifiedAmount);
        System.out.println("    💰 Has amount field: " + fieldMappings.containsKey("amount"));
        System.out.println("    🔄 Has transaction type: " + fieldMappings.containsKey("transactionType"));
        System.out.println("    ✅ Complete: " + (hasDate && hasDescription && hasAmount));

        return hasDate && hasDescription && hasAmount;
    }
    
    // Get available field options for UI
    public static String[] getAvailableFields() {
        return new String[]{
            "transactionDate",    // Required
            "description",        // Required
            "debitAmount",        // At least one amount required
            "creditAmount",       // At least one amount required
            "amount",             // Unified amount (requires transactionType)
            "transactionType",    // DR/CR indicator (required with unified amount)
            "referenceNumber",    // Optional
            "remarks"             // Optional
        };
    }
    
    // Get field display names for UI
    public static Map<String, String> getFieldDisplayNames() {
        Map<String, String> displayNames = Map.of(
            "transactionDate", "Transaction Date *",
            "description", "Description/Narration *",
            "debitAmount", "Debit Amount",
            "creditAmount", "Credit Amount",
            "amount", "Amount (Combined)",
            "transactionType", "Transaction Type (DR/CR)",
            "referenceNumber", "Reference Number",
            "remarks", "Remarks"
        );
        return displayNames;
    }
    
    // Get field descriptions for UI tooltips
    public static Map<String, String> getFieldDescriptions() {
        Map<String, String> descriptions = Map.of(
            "transactionDate", "Date when transaction occurred (Required)",
            "description", "Transaction description or narration (Required)",
            "debitAmount", "Amount debited from account (at least one amount field required)",
            "creditAmount", "Amount credited to account (at least one amount field required)",
            "amount", "Unified amount column - use with Transaction Type for DR/CR indication",
            "transactionType", "DR/CR indicator column - required when using unified amount",
            "referenceNumber", "Transaction reference or check number",
            "remarks", "Additional remarks or notes"
        );
        return descriptions;
    }
    
    // Helper method to get date format for a field (used by UniversalExcelParserService)
    public String getDateFormat(String fieldName) {
        if (dateFormats != null && dateFormats.containsKey(fieldName)) {
            return dateFormats.get(fieldName);
        }
        // Default date formats
        return "dd/MM/yyyy"; // Default format
    }
}