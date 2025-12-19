package com.personal.personalfinance.controller;

import com.personal.personalfinance.entity.ExcelUploadSummary;
import com.personal.personalfinance.repository.ExcelUploadSummaryRepository;
import com.personal.personalfinance.util.AuthUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/upload-summary")
@RequiredArgsConstructor
public class ExcelUploadController {
    
    
    private final ExcelUploadSummaryRepository excelUploadSummaryRepository;
    private final AuthUtils authUtils;
    
    @GetMapping("/latest")
    public ResponseEntity<ExcelUploadSummary> getLatestUploadSummary() {
        try {
            Long userId = authUtils.getCurrentUserId();
            System.out.println("Fetching latest upload summary for user: " + userId);
            
            Optional<ExcelUploadSummary> latestSummary = excelUploadSummaryRepository
                    .findTopByUserIdOrderByUploadedAtDesc(userId);
            
            if (latestSummary.isPresent()) {
                System.out.println("Found latest upload summary: " + latestSummary.get().getFileName() + " for user: " + userId);
                return ResponseEntity.ok(latestSummary.get());
            } else {
                System.out.println("No upload summary found for user: " + userId);
                return ResponseEntity.notFound().build();
            }
            
        } catch (Exception e) {
            System.out.println("Error fetching latest upload summary: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    @GetMapping("/history")
    public ResponseEntity<List<ExcelUploadSummary>> getUploadHistory() {
        try {
            Long userId = authUtils.getCurrentUserId();
            System.out.println("Fetching upload history for user: " + userId);
            
            List<ExcelUploadSummary> history = excelUploadSummaryRepository
                    .findByUserIdOrderByUploadedAtDesc(userId);
            
            System.out.println("Found " + history.size() + " upload summaries for user: " + userId);
            return ResponseEntity.ok(history);
            
        } catch (Exception e) {
            System.out.println("Error fetching upload history: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
    
    @GetMapping("/count")
    public ResponseEntity<Long> getUploadCount() {
        try {
            Long userId = authUtils.getCurrentUserId();
            System.out.println("Fetching upload count for user: " + userId);
            
            long count = excelUploadSummaryRepository.countByUserId(userId);
            
            System.out.println("User " + userId + " has " + count + " uploads");
            return ResponseEntity.ok(count);
            
        } catch (Exception e) {
            System.out.println("Error fetching upload count: " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
}