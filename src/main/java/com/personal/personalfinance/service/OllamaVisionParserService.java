package com.personal.personalfinance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

/**
 * Ollama Vision Parser Service
 *
 * Uses locally-running Ollama with a vision model (e.g., llava, llama3.2-vision)
 * to extract transactions from bank statement PDFs and photos.
 * Replaces Gemini Vision for PDF/image parsing. Completely free, runs locally.
 */
@Service
public class OllamaVisionParserService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${ollama.api.url:http://localhost:11434}")
    private String ollamaBaseUrl;

    @Value("${ollama.api.enabled:false}")
    private boolean apiEnabled;

    @Value("${ollama.vision.enabled:true}")
    private boolean visionEnabled;

    @Value("${ollama.vision.model:llava:7b}")
    private String modelName;

    @Value("${ollama.vision.max.output.tokens:8192}")
    private int maxOutputTokens;

    @Value("${ollama.vision.pages.per.batch:3}")
    private int pagesPerBatch;

    @Value("${ollama.vision.min.transactions.threshold:3}")
    private int minTransactionsThreshold;

    @Value("${ollama.vision.timeout:180000}")
    private int timeoutMs;

    // Statistics
    private int totalCalls = 0;
    private int successfulExtractions = 0;
    private int failedExtractions = 0;

    public OllamaVisionParserService() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);   // 10s to connect
        factory.setReadTimeout(180000);     // 3 min for local model inference
        this.restTemplate = new RestTemplate(factory);
        this.objectMapper = new ObjectMapper();
    }

    public boolean isAvailable() {
        if (!apiEnabled || !visionEnabled) return false;
        // Quick health check - Ollama responds to GET /api/tags
        try {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    ollamaBaseUrl + "/api/tags", String.class);
            return response.getStatusCode() == HttpStatus.OK;
        } catch (Exception e) {
            System.out.println("[Ollama Vision] Not reachable at " + ollamaBaseUrl + ": " + e.getMessage());
            return false;
        }
    }

    public int getMinTransactionsThreshold() {
        return minTransactionsThreshold;
    }

    /**
     * Extract transactions from a PDF file using Ollama Vision.
     * Renders PDF pages as images and sends them to Ollama.
     */
    public ExtractionResult extractFromPDF(MultipartFile file, String password) {
        if (!isAvailable()) {
            System.out.println("[Ollama Vision] Service not available");
            return new ExtractionResult(Collections.emptyList(), 0, "OLLAMA_VISION");
        }

        System.out.println("[Ollama Vision] Extracting transactions from PDF: " + file.getOriginalFilename());

        try {
            List<byte[]> pageImages = renderPDFToImages(file, password);
            if (pageImages.isEmpty()) {
                System.out.println("[Ollama Vision] No pages rendered from PDF");
                return new ExtractionResult(Collections.emptyList(), 0, "OLLAMA_VISION");
            }

            System.out.println("[Ollama Vision] Rendered " + pageImages.size() + " pages as images");
            return extractFromImages(pageImages);

        } catch (Exception e) {
            failedExtractions++;
            System.out.println("[Ollama Vision] PDF extraction failed: " + e.getMessage());
            return new ExtractionResult(Collections.emptyList(), 0, "OLLAMA_VISION");
        }
    }

    /**
     * Extract transactions from an image file (JPG/PNG) using Ollama Vision.
     */
    public ExtractionResult extractFromImage(MultipartFile file) {
        if (!isAvailable()) {
            System.out.println("[Ollama Vision] Service not available");
            return new ExtractionResult(Collections.emptyList(), 0, "OLLAMA_VISION");
        }

        System.out.println("[Ollama Vision] Extracting transactions from image: " + file.getOriginalFilename() +
                " (size: " + (file.getSize() / 1024) + " KB, type: " + file.getContentType() + ")");

        try {
            byte[] imageBytes = file.getBytes();
            System.out.println("[Ollama Vision] Image bytes read: " + imageBytes.length + ", sending to Ollama at " + ollamaBaseUrl);
            return extractFromImages(Collections.singletonList(imageBytes));
        } catch (Exception e) {
            failedExtractions++;
            System.out.println("[Ollama Vision] Image extraction failed: " + e.getClass().getSimpleName() + " - " + e.getMessage());
            e.printStackTrace();
            return new ExtractionResult(Collections.emptyList(), 0, "OLLAMA_VISION");
        }
    }

    /**
     * Core extraction: sends images to Ollama Vision in batches and collects results.
     */
    private ExtractionResult extractFromImages(List<byte[]> pageImages) {
        List<TransactionRow> allTransactions = new ArrayList<>();

        int totalBatches = (int) Math.ceil((double) pageImages.size() / pagesPerBatch);
        System.out.println("[Ollama Vision] Processing " + pageImages.size() + " pages in " + totalBatches + " batches");

        for (int batchStart = 0; batchStart < pageImages.size(); batchStart += pagesPerBatch) {
            int batchEnd = Math.min(batchStart + pagesPerBatch, pageImages.size());
            List<byte[]> batchImages = pageImages.subList(batchStart, batchEnd);
            int batchNum = (batchStart / pagesPerBatch) + 1;

            System.out.println("[Ollama Vision] Processing batch " + batchNum + "/" + totalBatches +
                    " (pages " + (batchStart + 1) + "-" + batchEnd + ")");

            try {
                totalCalls++;
                List<TransactionRow> batchResult = callOllamaVision(batchImages);
                if (batchResult != null && !batchResult.isEmpty()) {
                    allTransactions.addAll(batchResult);
                    System.out.println("[Ollama Vision] Batch " + batchNum + " extracted " + batchResult.size() + " transactions");
                }
            } catch (Exception e) {
                System.out.println("[Ollama Vision] Batch " + batchNum + " failed: " + e.getMessage());
            }
        }

        // Deduplicate
        allTransactions = deduplicateTransactions(allTransactions);

        if (!allTransactions.isEmpty()) {
            successfulExtractions++;
        } else {
            failedExtractions++;
        }

        System.out.println("[Ollama Vision] Total extracted: " + allTransactions.size() + " unique transactions");
        return new ExtractionResult(allTransactions, allTransactions.size(), "OLLAMA_VISION");
    }

    /**
     * Render PDF pages as PNG images using PDFBox PDFRenderer.
     */
    private List<byte[]> renderPDFToImages(MultipartFile file, String password) throws IOException {
        List<byte[]> images = new ArrayList<>();

        try (PDDocument document = password != null && !password.isEmpty()
                ? PDDocument.load(file.getInputStream(), password)
                : PDDocument.load(file.getInputStream())) {

            PDFRenderer renderer = new PDFRenderer(document);
            int pageCount = document.getNumberOfPages();
            int maxPages = Math.min(pageCount, 50);

            System.out.println("[Ollama Vision] Rendering " + maxPages + " pages (total: " + pageCount + ")");

            for (int i = 0; i < maxPages; i++) {
                try {
                    // 120 DPI for local models (lighter than 150 DPI used for cloud APIs)
                    BufferedImage image = renderer.renderImageWithDPI(i, 120);
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(image, "png", baos);
                    images.add(baos.toByteArray());
                    image.flush();
                } catch (Exception e) {
                    System.out.println("[Ollama Vision] Failed to render page " + (i + 1) + ": " + e.getMessage());
                }
            }
        }

        return images;
    }

    /**
     * Call Ollama Vision API with images and extraction prompt.
     * Uses /api/chat endpoint with vision model.
     */
    @SuppressWarnings("unchecked")
    private List<TransactionRow> callOllamaVision(List<byte[]> images) {
        String url = ollamaBaseUrl + "/api/chat";

        // Build images as base64 list
        List<String> base64Images = new ArrayList<>();
        for (byte[] imageBytes : images) {
            base64Images.add(Base64.getEncoder().encodeToString(imageBytes));
        }

        // Build message
        Map<String, Object> message = new HashMap<>();
        message.put("role", "user");
        message.put("content", buildExtractionPrompt());
        message.put("images", base64Images);

        // Build request body
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", modelName);
        requestBody.put("messages", Collections.singletonList(message));
        requestBody.put("stream", false);

        // Model options
        Map<String, Object> options = new HashMap<>();
        options.put("temperature", 0.1);
        options.put("num_predict", maxOutputTokens);
        requestBody.put("options", options);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            System.out.println("[Ollama Vision] Calling Ollama API at " + url + " with model " + modelName +
                    " (" + base64Images.size() + " images, base64 size: " + base64Images.stream().mapToInt(String::length).sum() / 1024 + " KB)");
            long startTime = System.currentTimeMillis();

            ResponseEntity<Map> response = restTemplate.exchange(
                    url, HttpMethod.POST, entity, Map.class);

            long elapsed = System.currentTimeMillis() - startTime;
            System.out.println("[Ollama Vision] API response received in " + elapsed + "ms, status: " + response.getStatusCode());

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                String responseText = extractTextFromResponse(response.getBody());
                if (responseText != null) {
                    return parseJsonResponse(responseText);
                }
            }
        } catch (Exception e) {
            System.out.println("[Ollama Vision] API call failed: " + e.getClass().getSimpleName() + " - " + e.getMessage());
            e.printStackTrace();
        }

        return Collections.emptyList();
    }

    /**
     * Build the extraction prompt for Ollama Vision.
     * Kept shorter and clearer than Gemini prompt for better local model performance.
     */
    private String buildExtractionPrompt() {
        return "Extract ALL transactions from this bank/credit card statement image.\n\n" +
                "For each transaction extract: date, description, amount, type (DR for debit, CR for credit).\n" +
                "Dates must be DD/MM/YYYY. Amounts must be numeric only (no commas, no currency symbols).\n" +
                "If no CR/DR indicator, assume DR.\n" +
                "Skip headers, footers, summaries, balances.\n\n" +
                "Respond with ONLY a JSON array. No explanation, no markdown.\n" +
                "Format: [{\"date\":\"15/01/2025\",\"description\":\"AMAZON PAY\",\"amount\":\"1299.00\",\"type\":\"DR\"}]";
    }

    /**
     * Extract text from Ollama response.
     * Ollama format: { "message": { "role": "assistant", "content": "..." }, "done": true }
     */
    @SuppressWarnings("unchecked")
    private String extractTextFromResponse(Map<String, Object> response) {
        try {
            Map<String, Object> message = (Map<String, Object>) response.get("message");
            if (message != null) {
                String content = (String) message.get("content");
                return content != null ? content.trim() : null;
            }
        } catch (Exception e) {
            System.out.println("[Ollama Vision] Response parse error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Parse JSON response into TransactionRow objects.
     * Handles markdown code fences, preamble text, partial JSON.
     */
    private List<TransactionRow> parseJsonResponse(String responseText) {
        if (responseText == null || responseText.trim().isEmpty()) {
            return Collections.emptyList();
        }

        String cleaned = responseText.trim();

        // Strip markdown code fences
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.substring(7);
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3);
        }
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }
        cleaned = cleaned.trim();

        // Find JSON array boundaries
        int start = cleaned.indexOf('[');
        int end = cleaned.lastIndexOf(']');
        if (start == -1 || end == -1 || end <= start) {
            System.out.println("[Ollama Vision] No JSON array found in response");
            return Collections.emptyList();
        }
        cleaned = cleaned.substring(start, end + 1);

        // Parse using Jackson
        try {
            List<TransactionRow> rows = objectMapper.readValue(cleaned,
                    new TypeReference<List<TransactionRow>>() {});
            rows.removeIf(row -> row.getDate() == null || row.getDate().isEmpty()
                    || row.getAmount() == null || row.getAmount().isEmpty());
            return rows;
        } catch (Exception e) {
            System.out.println("[Ollama Vision] JSON parse failed, attempting recovery: " + e.getMessage());

            // Recovery: find last complete object and try partial parse
            int lastComplete = cleaned.lastIndexOf("},");
            if (lastComplete > 0) {
                String partial = cleaned.substring(0, lastComplete + 1) + "]";
                try {
                    List<TransactionRow> rows = objectMapper.readValue(partial,
                            new TypeReference<List<TransactionRow>>() {});
                    rows.removeIf(row -> row.getDate() == null || row.getDate().isEmpty()
                            || row.getAmount() == null || row.getAmount().isEmpty());
                    System.out.println("[Ollama Vision] Recovered " + rows.size() + " transactions from partial JSON");
                    return rows;
                } catch (Exception e2) {
                    System.out.println("[Ollama Vision] Recovery also failed: " + e2.getMessage());
                }
            }
            return Collections.emptyList();
        }
    }

    /**
     * Deduplicate transactions by (date + description + amount).
     */
    private List<TransactionRow> deduplicateTransactions(List<TransactionRow> transactions) {
        Set<String> seen = new LinkedHashSet<>();
        List<TransactionRow> unique = new ArrayList<>();

        for (TransactionRow row : transactions) {
            String key = (row.getDate() + "|" + row.getDescription() + "|" + row.getAmount()).toLowerCase();
            if (seen.add(key)) {
                unique.add(row);
            }
        }

        if (unique.size() < transactions.size()) {
            System.out.println("[Ollama Vision] Deduplication removed " +
                    (transactions.size() - unique.size()) + " duplicate transactions");
        }

        return unique;
    }

    /**
     * Get service statistics.
     */
    public String getStatus() {
        if (!apiEnabled) {
            return "Ollama Vision: DISABLED";
        }
        return String.format(
                "Ollama Vision: ENABLED (model: %s, url: %s)\n" +
                        "  Total Calls: %d | Successful: %d | Failed: %d",
                modelName, ollamaBaseUrl, totalCalls, successfulExtractions, failedExtractions);
    }

    // ---- Inner classes (same structure as GeminiVisionParserService for easy swap) ----

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExtractionResult {
        private List<TransactionRow> transactions = new ArrayList<>();
        private int totalExtracted;
        private String source;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TransactionRow {
        private String date;
        private String description;
        private String amount;
        private String type; // "DR" or "CR"
    }
}
