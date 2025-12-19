package com.personal.personalfinance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PDFPreviewDTO {

    private String fileName;
    private List<String> headers; // Detected column headers from PDF
    private List<List<String>> previewRows; // First few rows of extracted data
    private Integer totalRows;
    private Integer totalColumns;
    private List<Integer> suggestedHeaderRows; // Potential header row indices
    private Map<String, FieldSuggestion> fieldSuggestions; // Suggested mappings
    private String extractedText; // Full extracted text for debugging
    private Boolean passwordRequired; // If PDF was password protected

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldSuggestion {
        private String fieldName;
        private Integer columnIndex;
        private Double confidence; // 0.0 to 1.0
        private String reason; // Why this mapping was suggested
        private List<String> sampleValues; // Sample values from this column

        // Auto-detected date format information
        private String detectedDateFormat; // Auto-detected format pattern (e.g., "dd-MMM-yyyy")
        private Double formatConfidence;   // Confidence in detected format (0.0 to 1.0)
        private String formatReason;       // Why this format was detected
    }

    // Helper method to get header at specific row
    public List<String> getHeadersAtRow(int rowIndex) {
        if (previewRows == null || rowIndex >= previewRows.size()) {
            return headers;
        }
        return previewRows.get(rowIndex);
    }

    // Helper method to check if a row looks like headers
    public boolean isLikelyHeaderRow(int rowIndex) {
        if (previewRows == null || rowIndex >= previewRows.size()) {
            return false;
        }

        List<String> row = previewRows.get(rowIndex);
        if (row == null || row.isEmpty()) {
            return false;
        }

        // Check if row contains typical header terms
        int headerTermCount = 0;
        String[] commonHeaderTerms = {
            "date", "transaction", "description", "narration", "amount",
            "debit", "credit", "withdrawal", "deposit",
            "reference", "remarks", "details", "balance"
        };

        for (String cell : row) {
            if (cell == null) continue;
            String cellLower = cell.toLowerCase().trim();
            for (String term : commonHeaderTerms) {
                if (cellLower.contains(term)) {
                    headerTermCount++;
                    break;
                }
            }
        }

        // If more than half the columns contain header-like terms
        return headerTermCount >= Math.max(1, row.size() / 2);
    }
}