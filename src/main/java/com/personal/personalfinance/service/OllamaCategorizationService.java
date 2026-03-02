package com.personal.personalfinance.service;

import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.repository.CategoryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Ollama AI Categorization Service - Local AI (no data sent to cloud)
 *
 * Replaces Gemini as Layer 4 fallback in MasterCategorizationService.
 * Uses locally-running Ollama with a text model for transaction categorization.
 *
 * Setup: ollama pull llama3.2
 */
@Service
public class OllamaCategorizationService {

    private final CategoryRepository categoryRepository;
    private final RestTemplate restTemplate;

    @Value("${ollama.api.url:http://localhost:11434}")
    private String ollamaBaseUrl;

    @Value("${ollama.api.enabled:false}")
    private boolean enabled;

    @Value("${ollama.categorization.model:llama3.2}")
    private String modelName;

    // Statistics
    private int totalCalls = 0;
    private int successfulPredictions = 0;
    private int failedPredictions = 0;

    public OllamaCategorizationService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);   // 10s to connect
        factory.setReadTimeout(60000);      // 60s for text inference (much faster than vision)
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * Predict category for uncategorized transaction using local Ollama AI
     */
    public Optional<AIPredictionResult> predictCategory(Transaction transaction, Long userId) {
        if (!isAvailable()) {
            System.out.println("[Ollama AI] Service not available");
            return Optional.empty();
        }

        if (transaction == null || userId == null) {
            return Optional.empty();
        }

        String description = buildDescription(transaction);
        System.out.println("\n[Ollama AI] ════════════════════════════════════════");
        System.out.println("[Ollama AI] Calling local AI for: " + truncate(description, 50));

        // Get user's available categories
        List<SpendCategory> userCategories = categoryRepository.findByUser_IdAndIsActiveTrue(userId);
        if (userCategories.isEmpty()) {
            System.out.println("[Ollama AI] No categories found for user");
            return Optional.empty();
        }

        List<String> categoryNames = userCategories.stream()
            .map(SpendCategory::getName)
            .collect(Collectors.toList());

        try {
            totalCalls++;

            String prompt = buildPrompt(description, categoryNames);
            String predictedCategory = callOllamaAPI(prompt);

            if (predictedCategory != null && !predictedCategory.isEmpty()) {
                SpendCategory matchedCategory = findMatchingCategory(userCategories, predictedCategory);

                if (matchedCategory != null) {
                    successfulPredictions++;
                    System.out.println("[Ollama AI] Predicted: " + matchedCategory.getName());
                    System.out.println("[Ollama AI] ════════════════════════════════════════\n");

                    return Optional.of(new AIPredictionResult(
                        matchedCategory.getName(),
                        predictedCategory,
                        80,
                        "OLLAMA_AI"
                    ));
                }
            }

            failedPredictions++;
            System.out.println("[Ollama AI] Could not predict category");
            System.out.println("[Ollama AI] ════════════════════════════════════════\n");
            return Optional.empty();

        } catch (Exception e) {
            failedPredictions++;
            System.out.println("[Ollama AI] Error: " + e.getMessage());
            System.out.println("[Ollama AI] ════════════════════════════════════════\n");
            return Optional.empty();
        }
    }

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

    @SuppressWarnings("unchecked")
    private String callOllamaAPI(String prompt) {
        try {
            String url = ollamaBaseUrl + "/api/chat";

            // Build message
            Map<String, Object> message = new HashMap<>();
            message.put("role", "user");
            message.put("content", prompt);

            // Build request body
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", modelName);
            requestBody.put("messages", Collections.singletonList(message));
            requestBody.put("stream", false);

            // Model options - low temperature for deterministic categorization
            Map<String, Object> options = new HashMap<>();
            options.put("temperature", 0.1);
            options.put("num_predict", 50); // Short response - just category name
            requestBody.put("options", options);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            long startTime = System.currentTimeMillis();
            ResponseEntity<Map> response = restTemplate.exchange(
                url, HttpMethod.POST, entity, Map.class);
            long elapsed = System.currentTimeMillis() - startTime;

            System.out.println("[Ollama AI] Response in " + elapsed + "ms");

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> msg = (Map<String, Object>) response.getBody().get("message");
                if (msg != null) {
                    String content = (String) msg.get("content");
                    return content != null ? content.trim() : null;
                }
            }

            return null;
        } catch (Exception e) {
            System.out.println("[Ollama AI] API Error: " + e.getMessage());
            return null;
        }
    }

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
            System.out.println("[Ollama AI] Applied category: " + category.getName());
            return true;
        }

        return false;
    }

    public boolean isAvailable() {
        if (!enabled) return false;
        try {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    ollamaBaseUrl + "/api/tags", String.class);
            return response.getStatusCode() == HttpStatus.OK;
        } catch (Exception e) {
            return false;
        }
    }

    public String getStatus() {
        if (!isAvailable()) {
            return "Ollama AI: DISABLED (Ollama not running)";
        }
        return String.format(
            "Ollama AI: ENABLED (model: %s)\n" +
            "  Total Calls: %d | Successful: %d | Failed: %d | Rate: %.1f%%",
            modelName, totalCalls, successfulPredictions, failedPredictions,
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

    // Result record
    public record AIPredictionResult(
        String categoryName,
        String rawPrediction,
        int confidence,
        String source
    ) {}
}