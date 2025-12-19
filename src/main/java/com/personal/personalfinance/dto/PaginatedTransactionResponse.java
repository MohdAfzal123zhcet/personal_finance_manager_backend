package com.personal.personalfinance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated response wrapper for transactions.
 * Provides pagination metadata along with transaction data.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaginatedTransactionResponse {

    private List<TransactionDTO> content;

    private int page;           // Current page number (0-indexed)
    private int size;           // Page size
    private long totalElements; // Total number of transactions
    private int totalPages;     // Total number of pages
    private boolean first;      // Is this the first page?
    private boolean last;       // Is this the last page?
    private boolean hasNext;    // Are there more pages after this?
    private boolean hasPrevious; // Are there pages before this?
}
