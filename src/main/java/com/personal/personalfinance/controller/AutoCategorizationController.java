package com.personal.personalfinance.controller;

import com.personal.personalfinance.entity.TransactionCategorizationPattern;
import com.personal.personalfinance.service.AutoCategorizationService;
import com.personal.personalfinance.service.MasterCategorizationService;
import com.personal.personalfinance.service.RuleBasedCategorizationService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auto-categorization")
@RequiredArgsConstructor
@Validated
public class AutoCategorizationController {

    private final AutoCategorizationService autoCategorizationService;
    private final MasterCategorizationService masterCategorizationService;
    private final RuleBasedCategorizationService ruleBasedCategorizationService;
    
    /**
     * Get all categorization patterns for the current user
     */
    @GetMapping("/patterns")
    public ResponseEntity<List<PatternDTO>> getUserPatterns() {
        System.out.println("==> getUserPatterns() - fetching patterns for current user");
        
        try {
            List<TransactionCategorizationPattern> patterns = autoCategorizationService.getUserPatterns();
            List<PatternDTO> patternDTOs = patterns.stream()
                    .map(this::convertToDTO)
                    .toList();
            
            System.out.println("<== getUserPatterns() - returned " + patternDTOs.size() + " patterns");
            return ResponseEntity.ok(patternDTOs);
            
        } catch (Exception e) {
            System.out.println("<== getUserPatterns() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    /**
     * Create a new categorization pattern
     */
    @PostMapping("/patterns")
    public ResponseEntity<PatternDTO> createPattern(@Valid @RequestBody CreatePatternRequest request) {
        System.out.println("==> createPattern() - keyword: " + request.getKeyword() + ", categoryId: " + request.getCategoryId());
        
        try {
            TransactionCategorizationPattern pattern = autoCategorizationService.createPattern(
                    request.getKeyword(), 
                    request.getCategoryId()
            );
            
            PatternDTO patternDTO = convertToDTO(pattern);
            System.out.println("<== createPattern() - created pattern with ID: " + pattern.getId());
            return ResponseEntity.ok(patternDTO);
            
        } catch (IllegalArgumentException e) {
            System.out.println("<== createPattern() - validation error: " + e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            System.out.println("<== createPattern() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    /**
     * Delete a categorization pattern
     */
    @DeleteMapping("/patterns/{patternId}")
    public ResponseEntity<Void> deletePattern(@PathVariable Long patternId) {
        System.out.println("==> deletePattern() - patternId: " + patternId);
        
        try {
            autoCategorizationService.deletePattern(patternId);
            System.out.println("<== deletePattern() - deleted pattern ID: " + patternId);
            return ResponseEntity.ok().build();
            
        } catch (IllegalArgumentException e) {
            System.out.println("<== deletePattern() - not found or unauthorized: " + e.getMessage());
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            System.out.println("<== deletePattern() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    /**
     * Get patterns by category
     */
    @GetMapping("/patterns/category/{categoryId}")
    public ResponseEntity<List<PatternDTO>> getPatternsByCategory(@PathVariable Long categoryId) {
        System.out.println("==> getPatternsByCategory() - categoryId: " + categoryId);
        
        try {
            List<TransactionCategorizationPattern> patterns = autoCategorizationService.getPatternsByCategory(categoryId);
            List<PatternDTO> patternDTOs = patterns.stream()
                    .map(this::convertToDTO)
                    .toList();
            
            System.out.println("<== getPatternsByCategory() - returned " + patternDTOs.size() + " patterns");
            return ResponseEntity.ok(patternDTOs);
            
        } catch (Exception e) {
            System.out.println("<== getPatternsByCategory() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    /**
     * Extract keywords from a given text (for testing/preview purposes)
     */
    @PostMapping("/extract-keywords")
    public ResponseEntity<List<String>> extractKeywords(@Valid @RequestBody ExtractKeywordsRequest request) {
        System.out.println("==> extractKeywords() - text: " + request.getText());
        
        try {
            List<String> keywords = autoCategorizationService.extractKeywords(request.getText());
            System.out.println("<== extractKeywords() - extracted " + keywords.size() + " keywords");
            return ResponseEntity.ok(keywords);
            
        } catch (Exception e) {
            System.out.println("<== extractKeywords() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    /**
     * Convert TransactionCategorizationPattern to PatternDTO
     */
    private PatternDTO convertToDTO(TransactionCategorizationPattern pattern) {
        return PatternDTO.builder()
                .id(pattern.getId())
                .keyword(pattern.getKeyword())
                .categoryId(pattern.getCategoryId())
                .categoryName(pattern.getCategoryName())
                .createdAt(pattern.getCreatedAt())
                .updatedAt(pattern.getUpdatedAt())
                .build();
    }
    
    /**
     * DTO for pattern response
     */
    @Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PatternDTO {
        private Long id;
        private String keyword;
        private Long categoryId;
        private String categoryName;
        private java.time.LocalDateTime createdAt;
        private java.time.LocalDateTime updatedAt;
    }
    
    /**
     * Request DTO for creating a pattern
     */
    @Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class CreatePatternRequest {
        @NotBlank(message = "Keyword is required")
        private String keyword;
        
        @NotNull(message = "Category ID is required")
        private Long categoryId;
    }
    
    /**
     * Request DTO for extracting keywords
     */
    @Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class ExtractKeywordsRequest {
        @NotBlank(message = "Text is required")
        private String text;
    }

    // ═══════════════════════════════════════════════════════════════
    // CATEGORIZATION ENGINE STATS & INFO
    // ═══════════════════════════════════════════════════════════════

    /**
     * Get categorization engine status and statistics
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getCategorizationStats() {
        System.out.println("==> getCategorizationStats() - fetching categorization engine stats");

        try {
            MasterCategorizationService.CategorizationStats stats = masterCategorizationService.getStats();

            Map<String, Object> response = new HashMap<>();
            response.put("status", masterCategorizationService.getStatus());
            response.put("isAvailable", masterCategorizationService.isAvailable());

            // Overall stats
            response.put("totalAttempts", stats.totalAttempts());
            response.put("overallSuccessRate", String.format("%.1f%%", stats.overallSuccessRate()));

            // Layer breakdown
            Map<String, Object> layerStats = new HashMap<>();
            layerStats.put("layer1_rules", Map.of(
                "matches", stats.ruleBasedMatches(),
                "rate", String.format("%.1f%%", stats.ruleBasedRate()),
                "totalPatterns", stats.totalRules()
            ));
            layerStats.put("layer2_smart", Map.of(
                "matches", stats.smartMatches(),
                "rate", String.format("%.1f%%", stats.smartRate())
            ));
            layerStats.put("layer3_basic", Map.of(
                "matches", stats.fallbackMatches(),
                "rate", String.format("%.1f%%", stats.fallbackRate())
            ));
            layerStats.put("noMatch", stats.noMatches());
            response.put("layerStats", layerStats);

            // Available rule categories
            response.put("availableRuleCategories", ruleBasedCategorizationService.getAvailableCategories());

            System.out.println("<== getCategorizationStats() - returned stats");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            System.out.println("<== getCategorizationStats() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Reset categorization statistics (for testing)
     */
    @PostMapping("/stats/reset")
    public ResponseEntity<Map<String, String>> resetStats() {
        System.out.println("==> resetStats() - resetting categorization stats");

        try {
            masterCategorizationService.resetStats();
            return ResponseEntity.ok(Map.of("message", "Statistics reset successfully"));
        } catch (Exception e) {
            System.out.println("<== resetStats() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get available pre-defined rule categories
     */
    @GetMapping("/rule-categories")
    public ResponseEntity<List<String>> getRuleCategories() {
        System.out.println("==> getRuleCategories() - fetching available rule categories");

        try {
            List<String> categories = ruleBasedCategorizationService.getAvailableCategories();
            System.out.println("<== getRuleCategories() - returned " + categories.size() + " categories");
            return ResponseEntity.ok(categories);
        } catch (Exception e) {
            System.out.println("<== getRuleCategories() - error: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
}