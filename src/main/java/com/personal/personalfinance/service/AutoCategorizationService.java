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

        if (transaction.getUser() == null || transaction.getCategory() != null) {
            return false;
        }

        String combinedText = String.join(" ",
                Optional.ofNullable(transaction.getDescription()).orElse(""),
                Optional.ofNullable(transaction.getRemarks()).orElse(""),
                Optional.ofNullable(transaction.getReferenceNumber()).orElse("")
        );

        List<String> keywords = extractKeywords(combinedText);
        if (keywords.isEmpty()) return false;

        Long userId = transaction.getUser().getId();

        List<TransactionCategorizationPattern> matches =
                patternRepository.findByUserIdAndKeywordInIgnoreCase(userId, keywords);

        if (matches.isEmpty()) return false;

        // Prefer strongest keyword
        matches.sort(
                Comparator.comparingInt(
                        (TransactionCategorizationPattern p) ->
                                p.getKeyword() != null ? p.getKeyword().length() : 0
                ).reversed()
        );


        TransactionCategorizationPattern best = matches.get(0);

        transaction.setCategory(best.getCategory());
        transaction.setAutoCategorized(true);
        transaction.setCategorizationKeyword(best.getKeyword());

        return true;
    }


    /**
     * Learn patterns from a manually categorized transaction
     * NOW SAVES ALL MEANINGFUL KEYWORDS (not just one!)
     */
    @Transactional
    public void learnFromCategorization(Transaction transaction, SpendCategory category) {

        String combinedText = String.join(" ",
                Optional.ofNullable(transaction.getDescription()).orElse(""),
                Optional.ofNullable(transaction.getRemarks()).orElse("")
        );

        List<String> keywords = extractKeywords(combinedText);

        if (keywords.isEmpty()) {
            System.out.println("[AutoCategorization] No keywords found to learn from: " + combinedText);
            return;
        }

        Long userId = transaction.getUser().getId();
        int savedCount = 0;

        // Save ALL meaningful keywords (length >= 3), not just one!
        for (String keyword : keywords) {
            if (keyword.length() >= 3) {
                String normalizedKeyword = keyword.toLowerCase();

                if (!patternRepository.existsByUser_IdAndKeyword(userId, normalizedKeyword)) {
                    patternRepository.save(
                            new TransactionCategorizationPattern(normalizedKeyword, transaction.getUser(), category)
                    );
                    savedCount++;
                    System.out.println("[AutoCategorization] Learned: '" + normalizedKeyword + "' -> " + category.getName());
                }
            }
        }

        System.out.println("[AutoCategorization] Saved " + savedCount + " new patterns from: " +
            combinedText.substring(0, Math.min(50, combinedText.length())) + "...");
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