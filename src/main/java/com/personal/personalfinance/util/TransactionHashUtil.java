package com.personal.personalfinance.util;

import com.personal.personalfinance.dto.TransactionDTO;
import com.personal.personalfinance.entity.Account;
import org.apache.commons.codec.digest.DigestUtils;

/**
 * Utility class for generating transaction hashes.
 * Single source of truth for duplicate detection hashing.
 */
public class TransactionHashUtil {

    /**
     * Generate transaction hash using unified 6-field format.
     * Format: userId|accountNumber|transactionDate|debitAmount|creditAmount|description
     *
     * @param dto Transaction data
     * @param account Account entity (must have user loaded)
     * @return SHA-256 hash string
     */
    public static String generateHash(TransactionDTO dto, Account account) {
        Long userId = account.getUser() != null ? account.getUser().getId() : null;
        String transactionDate = dto.getTransactionDateTime() != null
            ? dto.getTransactionDateTime().toLocalDate().toString() : "";

        String dataToHash = String.format("%s|%s|%s|%s|%s|%s",
                userId != null ? userId.toString() : "",
                account.getAccountNumber() != null ? account.getAccountNumber() : "",
                transactionDate,
                dto.getDebitAmount() != null ? dto.getDebitAmount().toString() : "0",
                dto.getCreditAmount() != null ? dto.getCreditAmount().toString() : "0",
                dto.getDescription() != null ? dto.getDescription() : ""
        );

        return DigestUtils.sha256Hex(dataToHash);
    }
}
