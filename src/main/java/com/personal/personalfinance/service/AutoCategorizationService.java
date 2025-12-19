package com.personal.personalfinance.service;

import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.entity.TransactionCategorizationPattern;
import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.repository.TransactionCategorizationPatternRepository;
import com.personal.personalfinance.repository.CategoryRepository;
import com.personal.personalfinance.repository.UserRepository;
import com.personal.personalfinance.util.AuthUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AutoCategorizationService {
    
    
    private final TransactionCategorizationPatternRepository patternRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final AuthUtils authUtils;
    
    // Common UPI/Banking terms to ignore during keyword extraction
    private static final Set<String> IGNORE_KEYWORDS = Set.of(
        "upi", "imps", "neft", "rtgs", "transaction", "transfer", "payment", "bank", "ltd", "limited",
        "pvt", "private", "from", "paid", "sent", "received", "using", "via", "through", "axis", "hdfc",
        "icici", "sbi", "yes", "kotak", "icio", "yesb", "barb", "ptmupi", "paytm", "phonepe", "gpay",
        "mobikwik", "freecharge", "ref", "txn", "ach", "ecs", "clearing", "settlement", "charges",
        "fee", "commission", "gst", "tax", "service", "online", "mobile", "internet", "card", "debit",
        "credit", "wallet", "prepaid", "postpaid", "bill", "recharge", "top", "topup", "balance",
        "account", "number", "code", "id", "reference", "rrn", "utr", "ifsc", "swift", "iban",
        "merchant", "pos", "atm", "cash", "withdrawal", "deposit", "refund", "reversal"
    );
    
    /**
     * Extract meaningful keywords from transaction description for pattern creation
     */
    public List<String> extractKeywords(String description) {
        if (description == null || description.trim().isEmpty()) {
            return Collections.emptyList();
        }
        
        System.out.println("Extracting keywords from: " + description);
        
        // Clean and normalize the description
        String cleaned = cleanDescription(description);
        System.out.println("Cleaned description: " + cleaned);
        
        // Split into words and filter
        List<String> keywords = Arrays.stream(cleaned.split("\\s+"))
                .map(String::toLowerCase)
                .filter(word -> isValidKeyword(word))
                .distinct()
                .collect(Collectors.toList());
        
        System.out.println("Extracted keywords: " + keywords);
        return keywords;
    }
    
    /**
     * Clean transaction description by removing UPI prefixes, reference numbers, etc.
     */
    private String cleanDescription(String description) {
        return description
                // Remove UPI/ IMPS/ prefixes
                .replaceAll("^(UPI|IMPS|NEFT|RTGS)[-/]", "")
                // Remove reference numbers (sequences of digits)
                .replaceAll("\\b\\d{6,}\\b", "")
                // Remove bank codes like YESB0PTMUPI, BARB0TRDKIN
                .replaceAll("\\b[A-Z]{4}\\d[A-Z0-9]+\\b", "")
                // Remove @bank suffixes like @paytm, @okaxis
                .replaceAll("@[a-zA-Z]+", "")
                // Remove special characters but keep spaces and hyphens
                .replaceAll("[^a-zA-Z0-9\\s\\-]", " ")
                // Remove extra spaces
                .replaceAll("\\s+", " ")
                .trim();
    }
    
    /**
     * Check if a word is a valid keyword for categorization
     */
    private boolean isValidKeyword(String word) {
        return word.length() >= 3 && 
               !IGNORE_KEYWORDS.contains(word.toLowerCase()) &&
               !word.matches("\\d+"); // Not purely numeric
    }
    
    /**
     * Auto-categorize a transaction based on existing patterns
     */
    @Transactional
    public boolean autoCategorizeTrnsaction(Transaction transaction) {
        if (transaction.getUser() == null) {
            System.out.println("Transaction has no user, cannot auto-categorize");
            return false;
        }
        
        Long userId = transaction.getUser().getId();
        List<String> keywords = extractKeywords(transaction.getDescription());
        
        if (keywords.isEmpty()) {
            System.out.println("No keywords found for transaction: " + transaction.getDescription());
            return false;
        }
        
        // Convert to lowercase for case-insensitive matching
        List<String> lowercaseKeywords = keywords.stream()
                .map(String::toLowerCase)
                .collect(Collectors.toList());
        
        // Find matching patterns
        List<TransactionCategorizationPattern> matchingPatterns = 
                patternRepository.findByUserIdAndKeywordInIgnoreCase(userId, lowercaseKeywords);
        
        if (!matchingPatterns.isEmpty()) {
            // Use the first matching pattern
            TransactionCategorizationPattern pattern = matchingPatterns.get(0);
            transaction.setCategory(pattern.getCategory());
            transaction.setAutoCategorized(true);
            transaction.setCategorizationKeyword(pattern.getKeyword());
            
            System.out.println("Auto-categorized transaction " + transaction.getId() + " with category '" + pattern.getCategoryName() + "' using keyword '" + pattern.getKeyword() + "'");
            return true;
        }
        
        System.out.println("No matching patterns found for transaction: " + transaction.getDescription());
        return false;
    }
    
    /**
     * Learn patterns from a manually categorized transaction
     */
    @Transactional
    public void learnFromCategorization(Transaction transaction, SpendCategory category) {
        if (transaction.getUser() == null) {
            System.out.println("Transaction has no user, cannot learn patterns");
            return;
        }
        
        Long userId = transaction.getUser().getId();
        List<String> keywords = extractKeywords(transaction.getDescription());
        
        System.out.println("Learning patterns from categorization: transaction=" + transaction.getId() + ", category=" + category.getName() + ", keywords=" + keywords);
        
        for (String keyword : keywords) {
            try {
                // Check if pattern already exists
                if (!patternRepository.existsByUser_IdAndKeyword(userId, keyword.toLowerCase())) {
                    TransactionCategorizationPattern pattern = new TransactionCategorizationPattern(
                            keyword.toLowerCase(), 
                            transaction.getUser(), 
                            category
                    );
                    patternRepository.save(pattern);
                    System.out.println("Saved new pattern: keyword='" + keyword + "', category='" + category.getName() + "'");
                } else {
                    System.out.println("Pattern already exists for keyword='" + keyword + "', skipping");
                }
            } catch (Exception e) {
                System.out.println("Failed to save pattern for keyword='" + keyword + "': " + e.getMessage());
            }
        }
    }
    
    /**
     * Get all patterns for current user
     */
    public List<TransactionCategorizationPattern> getUserPatterns() {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            return Collections.emptyList();
        }
        return patternRepository.findByUser_IdOrderByKeywordAsc(userId);
    }
    
    /**
     * Create a pattern manually
     */
    @Transactional
    public TransactionCategorizationPattern createPattern(String keyword, Long categoryId) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalStateException("User not authenticated");
        }
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        
        SpendCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found"));
        
        // Check if pattern already exists
        String normalizedKeyword = keyword.toLowerCase().trim();
        if (patternRepository.existsByUser_IdAndKeyword(userId, normalizedKeyword)) {
            throw new IllegalArgumentException("Pattern already exists for keyword: " + keyword);
        }
        
        TransactionCategorizationPattern pattern = new TransactionCategorizationPattern(
                normalizedKeyword, user, category);
        
        return patternRepository.save(pattern);
    }
    
    /**
     * Delete a pattern
     */
    @Transactional
    public void deletePattern(Long patternId) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalStateException("User not authenticated");
        }
        
        TransactionCategorizationPattern pattern = patternRepository.findById(patternId)
                .orElseThrow(() -> new IllegalArgumentException("Pattern not found"));
        
        // Ensure user can only delete their own patterns
        if (!pattern.getUserId().equals(userId)) {
            throw new IllegalArgumentException("Unauthorized to delete this pattern");
        }
        
        patternRepository.delete(pattern);
        System.out.println("Deleted pattern: keyword='" + pattern.getKeyword() + "', category='" + pattern.getCategoryName() + "'");
    }
    
    /**
     * Get patterns by category
     */
    public List<TransactionCategorizationPattern> getPatternsByCategory(Long categoryId) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            return Collections.emptyList();
        }
        return patternRepository.findByUser_IdAndCategory_Id(userId, categoryId);
    }
}