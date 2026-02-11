package com.personal.personalfinance.service;

import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.repository.CategoryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Gemini AI Categorization Service
 *
 * Used as LAST LAYER when rule-based and pattern-based matching fails.
 * Calls Google Gemini API to predict transaction category.
 */
@Service
public class GeminiCategorizationService {

    private final CategoryRepository categoryRepository;
    private final RestTemplate restTemplate;

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.api.enabled:false}")
    private boolean enabled;

    public GeminiCategorizationService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
        this.restTemplate = new RestTemplate();
    }

    private static final String GEMINI_API_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent";

    // Statistics
    private int totalCalls = 0;

    private int successfulPredictions = 0;
    private int failedPredictions = 0;

    /**
     * Predict category for uncategorized transaction using Gemini AI
     */
    public Optional<AIPredictionResult> predictCategory(Transaction transaction, Long userId) {
        if (!isAvailable()) {
            System.out.println("[Gemini AI] ❌ Service not available (API key not configured)");
            return Optional.empty();
        }

        if (transaction == null || userId == null) {
            return Optional.empty();
        }

        String description = buildDescription(transaction);
        System.out.println("\n[Gemini AI] ════════════════════════════════════════");
        System.out.println("[Gemini AI] 🤖 Calling AI for: " + truncate(description, 50));

        // Get user's available categories
        List<SpendCategory> userCategories = categoryRepository.findByUser_IdAndIsActiveTrue(userId);
        if (userCategories.isEmpty()) {
            System.out.println("[Gemini AI] ❌ No categories found for user");
            return Optional.empty();
        }

        List<String> categoryNames = userCategories.stream()
            .map(SpendCategory::getName)
            .collect(Collectors.toList());

        try {
            totalCalls++;

            // Build prompt
            String prompt = buildPrompt(description, categoryNames);

            // Call Gemini API
            String predictedCategory = callGeminiAPI(prompt);

            if (predictedCategory != null && !predictedCategory.isEmpty()) {
                // Find matching category from user's categories
                SpendCategory matchedCategory = findMatchingCategory(userCategories, predictedCategory);

                if (matchedCategory != null) {
                    successfulPredictions++;
                    System.out.println("[Gemini AI] ✅ Predicted: " + matchedCategory.getName());
                    System.out.println("[Gemini AI] ════════════════════════════════════════\n");

                    return Optional.of(new AIPredictionResult(
                        matchedCategory.getName(),
                        predictedCategory,
                        85,
                        "GEMINI_AI"
                    ));
                }
            }

            failedPredictions++;
            System.out.println("[Gemini AI] ❌ Could not predict category");
            System.out.println("[Gemini AI] ════════════════════════════════════════\n");
            return Optional.empty();

        } catch (Exception e) {
            failedPredictions++;
            System.out.println("[Gemini AI] ❌ Error: " + e.getMessage());
            System.out.println("[Gemini AI] ════════════════════════════════════════\n");
            return Optional.empty();
        }
    }

    /**
     * Build prompt for Gemini
     */
    private String buildPrompt(String transactionDescription, List<String> categories) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a financial transaction categorizer. ");
        prompt.append("Analyze the following bank transaction and categorize it.\n\n");
        prompt.append("Transaction: \"").append(transactionDescription).append("\"\n\n");
        prompt.append("Available categories:\n");
        for (int i = 0; i < categories.size(); i++) {
            prompt.append((i + 1)).append(". ").append(categories.get(i)).append("\n");
        }
        prompt.append("\nRespond with ONLY the category name that best matches this transaction. ");
        prompt.append("Do not include any explanation, just the category name exactly as listed above.");
        return prompt.toString();
    }

    /**
     * Call Gemini API
     */
    private String callGeminiAPI(String prompt) {
        try {
            String url = GEMINI_API_URL + "?key=" + apiKey;

            // Build request body
            Map<String, Object> requestBody = new HashMap<>();
            List<Map<String, Object>> contents = new ArrayList<>();
            Map<String, Object> content = new HashMap<>();
            List<Map<String, String>> parts = new ArrayList<>();
            Map<String, String> part = new HashMap<>();
            part.put("text", prompt);
            parts.add(part);
            content.put("parts", parts);
            contents.add(content);
            requestBody.put("contents", contents);

            // Generation config for concise response
            Map<String, Object> generationConfig = new HashMap<>();
            generationConfig.put("temperature", 0.1);
            generationConfig.put("maxOutputTokens", 50);
            requestBody.put("generationConfig", generationConfig);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            ResponseEntity<Map> response = restTemplate.exchange(
                url,
                HttpMethod.POST,
                entity,
                Map.class
            );

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                return extractTextFromResponse(response.getBody());
            }

            return null;
        } catch (Exception e) {
            System.out.println("[Gemini AI] API Error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Extract text from Gemini response
     */
    @SuppressWarnings("unchecked")
    private String extractTextFromResponse(Map<String, Object> response) {
        try {
            List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
            if (candidates != null && !candidates.isEmpty()) {
                Map<String, Object> candidate = candidates.get(0);
                Map<String, Object> content = (Map<String, Object>) candidate.get("content");
                if (content != null) {
                    List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
                    if (parts != null && !parts.isEmpty()) {
                        String text = (String) parts.get(0).get("text");
                        return text != null ? text.trim() : null;
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("[Gemini AI] Parse Error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Find matching category from user's categories
     */
    private SpendCategory findMatchingCategory(List<SpendCategory> userCategories, String predicted) {
        String predictedLower = predicted.toLowerCase().trim();

        // Exact match
        for (SpendCategory cat : userCategories) {
            if (cat.getName().equalsIgnoreCase(predicted.trim())) {
                return cat;
            }
        }

        // Contains match
        for (SpendCategory cat : userCategories) {
            if (cat.getName().toLowerCase().contains(predictedLower) ||
                predictedLower.contains(cat.getName().toLowerCase())) {
                return cat;
            }
        }

        return null;
    }

    /**
     * Apply AI prediction to transaction
     */
    public boolean applyCategory(Transaction transaction, AIPredictionResult prediction, Long userId) {
        if (prediction == null || userId == null) {
            return false;
        }

        Optional<SpendCategory> categoryOpt = categoryRepository
            .findByUserIdAndNameIgnoreCase(userId, prediction.categoryName());

        if (categoryOpt.isPresent()) {
            SpendCategory category = categoryOpt.get();
            transaction.setCategory(category);
            transaction.setAutoCategorized(true);
            transaction.setCategorizationKeyword("AI:" + prediction.rawPrediction());
            System.out.println("[Gemini AI] Applied category: " + category.getName());
            return true;
        }

        return false;
    }

    /**
     * Check if service is available
     */
    public boolean isAvailable() {
        return enabled && apiKey != null && !apiKey.isEmpty() && !apiKey.equals("your-api-key-here");
    }

    /**
     * Get service status
     */
    public String getStatus() {
        if (!isAvailable()) {
            return "Gemini AI: DISABLED (API key not configured)";
        }
        return String.format(
            "Gemini AI: ENABLED\n" +
            "├─ Total Calls: %d\n" +
            "├─ Successful: %d\n" +
            "├─ Failed: %d\n" +
            "└─ Success Rate: %.1f%%",
            totalCalls,
            successfulPredictions,
            failedPredictions,
            totalCalls > 0 ? (successfulPredictions * 100.0 / totalCalls) : 0
        );
    }

    /**
     * Get statistics
     */
    public AIStats getStats() {
        return new AIStats(
            totalCalls,
            successfulPredictions,
            failedPredictions,
            totalCalls > 0 ? (successfulPredictions * 100.0 / totalCalls) : 0
        );
    }

    // Helper methods
    private String buildDescription(Transaction transaction) {
        StringBuilder sb = new StringBuilder();
        if (transaction.getDescription() != null) {
            sb.append(transaction.getDescription());
        }
        if (transaction.getRemarks() != null) {
            sb.append(" ").append(transaction.getRemarks());
        }
        return sb.toString().trim();
    }

    private String truncate(String text, int len) {
        if (text == null) return "";
        return text.length() > len ? text.substring(0, len) + "..." : text;
    }

    // Result records
    public record AIPredictionResult(
        String categoryName,
        String rawPrediction,
        int confidence,
        String source
    ) {}

    public record AIStats(
        int totalCalls,
        int successful,
        int failed,
        double successRate
    ) {}
}
