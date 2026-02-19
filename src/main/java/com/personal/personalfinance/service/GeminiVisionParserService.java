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
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

/**
 * Gemini Vision Parser Service
 *
 * Uses Gemini's multimodal (vision) capabilities to extract transactions
 * from credit card/bank statement PDFs and photos.
 * Works as a fallback when regex-based parsing fails.
 */
@Service
public class GeminiVisionParserService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.api.enabled:false}")
    private boolean apiEnabled;

    @Value("${gemini.vision.enabled:true}")
    private boolean visionEnabled;

    @Value("${gemini.vision.model:gemini-2.5-flash}")
    private String modelName;

    @Value("${gemini.vision.max.output.tokens:8192}")
    private int maxOutputTokens;

    @Value("${gemini.vision.pages.per.batch:5}")
    private int pagesPerBatch;

    @Value("${gemini.vision.min.transactions.threshold:3}")
    private int minTransactionsThreshold;

    // Statistics
    private int totalCalls = 0;
    private int successfulExtractions = 0;
    private int failedExtractions = 0;

    public GeminiVisionParserService() {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    public boolean isAvailable() {
        return apiEnabled && visionEnabled && apiKey != null && !apiKey.isEmpty() && !apiKey.equals("your-api-key-here");
    }

    public int getMinTransactionsThreshold() {
        return minTransactionsThreshold;
    }

    private String getApiUrl() {
        return "https://generativelanguage.googleapis.com/v1beta/models/" + modelName + ":generateContent?key=" + apiKey;
    }

    /**
     * Extract transactions from a PDF file using Gemini Vision.
     * Renders PDF pages as images and sends them to Gemini.
     */
    public ExtractionResult extractFromPDF(MultipartFile file, String password) {
        if (!isAvailable()) {
            System.out.println("[Gemini Vision] Service not available");
            return new ExtractionResult(Collections.emptyList(), 0, "GEMINI_VISION");
        }

        System.out.println("[Gemini Vision] Extracting transactions from PDF: " + file.getOriginalFilename());

        try {
            List<byte[]> pageImages = renderPDFToImages(file, password);
            if (pageImages.isEmpty()) {
                System.out.println("[Gemini Vision] No pages rendered from PDF");
                return new ExtractionResult(Collections.emptyList(), 0, "GEMINI_VISION");
            }

            System.out.println("[Gemini Vision] Rendered " + pageImages.size() + " pages as images");
            return extractFromImages(pageImages);

        } catch (Exception e) {
            failedExtractions++;
            System.out.println("[Gemini Vision] PDF extraction failed: " + e.getMessage());
            return new ExtractionResult(Collections.emptyList(), 0, "GEMINI_VISION");
        }
    }

    /**
     * Extract transactions from an image file (JPG/PNG) using Gemini Vision.
     */
    public ExtractionResult extractFromImage(MultipartFile file) {
        if (!isAvailable()) {
            System.out.println("[Gemini Vision] Service not available");
            return new ExtractionResult(Collections.emptyList(), 0, "GEMINI_VISION");
        }

        System.out.println("[Gemini Vision] Extracting transactions from image: " + file.getOriginalFilename());

        try {
            byte[] imageBytes = file.getBytes();
            return extractFromImages(Collections.singletonList(imageBytes));
        } catch (Exception e) {
            failedExtractions++;
            System.out.println("[Gemini Vision] Image extraction failed: " + e.getMessage());
            return new ExtractionResult(Collections.emptyList(), 0, "GEMINI_VISION");
        }
    }

    /**
     * Core extraction: sends images to Gemini Vision in batches and collects results.
     */
    private ExtractionResult extractFromImages(List<byte[]> pageImages) {
        List<TransactionRow> allTransactions = new ArrayList<>();

        // Process pages in batches
        int totalBatches = (int) Math.ceil((double) pageImages.size() / pagesPerBatch);
        System.out.println("[Gemini Vision] Processing " + pageImages.size() + " pages in " + totalBatches + " batches");

        for (int batchStart = 0; batchStart < pageImages.size(); batchStart += pagesPerBatch) {
            int batchEnd = Math.min(batchStart + pagesPerBatch, pageImages.size());
            List<byte[]> batchImages = pageImages.subList(batchStart, batchEnd);
            int batchNum = (batchStart / pagesPerBatch) + 1;

            System.out.println("[Gemini Vision] Processing batch " + batchNum + "/" + totalBatches +
                    " (pages " + (batchStart + 1) + "-" + batchEnd + ")");

            try {
                totalCalls++;
                List<TransactionRow> batchResult = callGeminiVision(batchImages);
                if (batchResult != null && !batchResult.isEmpty()) {
                    allTransactions.addAll(batchResult);
                    System.out.println("[Gemini Vision] Batch " + batchNum + " extracted " + batchResult.size() + " transactions");
                }
            } catch (Exception e) {
                System.out.println("[Gemini Vision] Batch " + batchNum + " failed: " + e.getMessage());
            }
        }

        // Deduplicate by (date + description + amount)
        allTransactions = deduplicateTransactions(allTransactions);

        if (!allTransactions.isEmpty()) {
            successfulExtractions++;
        } else {
            failedExtractions++;
        }

        System.out.println("[Gemini Vision] Total extracted: " + allTransactions.size() + " unique transactions");
        return new ExtractionResult(allTransactions, allTransactions.size(), "GEMINI_VISION");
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
            // Cap at 50 pages to avoid excessive API calls
            int maxPages = Math.min(pageCount, 50);

            System.out.println("[Gemini Vision] Rendering " + maxPages + " pages (total: " + pageCount + ")");

            for (int i = 0; i < maxPages; i++) {
                try {
                    // Render at 150 DPI - good balance between quality and size
                    BufferedImage image = renderer.renderImageWithDPI(i, 150);
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(image, "png", baos);
                    images.add(baos.toByteArray());

                    // Help GC with large images
                    image.flush();
                } catch (Exception e) {
                    System.out.println("[Gemini Vision] Failed to render page " + (i + 1) + ": " + e.getMessage());
                }
            }
        }

        return images;
    }

    /**
     * Call Gemini Vision API with images and extraction prompt.
     */
    @SuppressWarnings("unchecked")
    private List<TransactionRow> callGeminiVision(List<byte[]> images) {
        String url = getApiUrl();

        // Build parts: text prompt + images
        List<Map<String, Object>> parts = new ArrayList<>();

        // Add text prompt
        Map<String, Object> textPart = new HashMap<>();
        textPart.put("text", buildExtractionPrompt());
        parts.add(textPart);

        // Add images as inline_data
        for (byte[] imageBytes : images) {
            Map<String, Object> imagePart = new HashMap<>();
            Map<String, String> inlineData = new HashMap<>();
            inlineData.put("mime_type", "image/png");
            inlineData.put("data", Base64.getEncoder().encodeToString(imageBytes));
            imagePart.put("inline_data", inlineData);
            parts.add(imagePart);
        }

        // Build request body
        Map<String, Object> content = new HashMap<>();
        content.put("parts", parts);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", Collections.singletonList(content));

        // Generation config
        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("temperature", 0.1);
        generationConfig.put("maxOutputTokens", maxOutputTokens);
        requestBody.put("generationConfig", generationConfig);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                    url, HttpMethod.POST, entity, Map.class);

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                String responseText = extractTextFromResponse(response.getBody());
                if (responseText != null) {
                    return parseJsonResponse(responseText);
                }
            }
        } catch (Exception e) {
            System.out.println("[Gemini Vision] API call failed: " + e.getMessage());
        }

        return Collections.emptyList();
    }

    /**
     * Build the extraction prompt for Gemini Vision.
     */
    private String buildExtractionPrompt() {
        return "You are a financial document parser specializing in bank statements and credit card statements.\n\n" +
                "Extract ALL transactions from the statement image(s) shown above.\n\n" +
                "RULES:\n" +
                "1. Extract every transaction line you can find\n" +
                "2. For each transaction, extract: date, description, amount, and type (DR for debit/expense, CR for credit/refund)\n" +
                "3. Dates should be in DD/MM/YYYY format. If the year is 2-digit, expand it (e.g., 25 -> 2025)\n" +
                "4. Amounts should be numeric only (no commas, no currency symbols). Example: 1234.56\n" +
                "5. If a transaction has no explicit CR/DR indicator, assume DR (debit) unless the description clearly indicates a refund, reversal, or credit\n" +
                "6. Skip summary lines, headers, footers, page numbers, and non-transaction content\n" +
                "7. Skip lines like Opening Balance, Closing Balance, Total, Payment Due Date, Minimum Amount Due, Statement Summary\n\n" +
                "Respond with ONLY a valid JSON array. No explanation, no markdown code blocks, no extra text.\n" +
                "Each element must have exactly these 4 fields: \"date\", \"description\", \"amount\", \"type\"\n\n" +
                "Example output:\n" +
                "[{\"date\":\"15/01/2025\",\"description\":\"AMAZON PAY INDIA PVT LTD\",\"amount\":\"1299.00\",\"type\":\"DR\"}," +
                "{\"date\":\"16/01/2025\",\"description\":\"REFUND - FLIPKART\",\"amount\":\"499.00\",\"type\":\"CR\"}]";
    }

    /**
     * Extract text from Gemini response.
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
            System.out.println("[Gemini Vision] Response parse error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Parse Gemini's JSON response into TransactionRow objects.
     * Handles common issues: markdown code fences, preamble text, partial JSON.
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
            System.out.println("[Gemini Vision] No JSON array found in response");
            return Collections.emptyList();
        }
        cleaned = cleaned.substring(start, end + 1);

        // Parse using Jackson
        try {
            List<TransactionRow> rows = objectMapper.readValue(cleaned,
                    new TypeReference<List<TransactionRow>>() {});
            // Filter out any rows with missing required fields
            rows.removeIf(row -> row.getDate() == null || row.getDate().isEmpty()
                    || row.getAmount() == null || row.getAmount().isEmpty());
            return rows;
        } catch (Exception e) {
            System.out.println("[Gemini Vision] JSON parse failed, attempting recovery: " + e.getMessage());

            // Recovery: find last complete object and try partial parse
            int lastComplete = cleaned.lastIndexOf("},");
            if (lastComplete > 0) {
                String partial = cleaned.substring(0, lastComplete + 1) + "]";
                try {
                    List<TransactionRow> rows = objectMapper.readValue(partial,
                            new TypeReference<List<TransactionRow>>() {});
                    rows.removeIf(row -> row.getDate() == null || row.getDate().isEmpty()
                            || row.getAmount() == null || row.getAmount().isEmpty());
                    System.out.println("[Gemini Vision] Recovered " + rows.size() + " transactions from partial JSON");
                    return rows;
                } catch (Exception e2) {
                    System.out.println("[Gemini Vision] Recovery also failed: " + e2.getMessage());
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
            System.out.println("[Gemini Vision] Deduplication removed " +
                    (transactions.size() - unique.size()) + " duplicate transactions");
        }

        return unique;
    }

    /**
     * Get service statistics.
     */
    public String getStatus() {
        if (!isAvailable()) {
            return "Gemini Vision: DISABLED";
        }
        return String.format(
                "Gemini Vision: ENABLED (model: %s)\n" +
                        "  Total Calls: %d | Successful: %d | Failed: %d",
                modelName, totalCalls, successfulExtractions, failedExtractions);
    }

    // ---- Inner classes ----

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
