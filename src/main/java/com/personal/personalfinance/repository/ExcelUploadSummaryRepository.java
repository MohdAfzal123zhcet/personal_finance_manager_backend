package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.ExcelUploadSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExcelUploadSummaryRepository extends JpaRepository<ExcelUploadSummary, Long> {
    
    /**
     * Find the latest upload summary for a specific user
     */
    Optional<ExcelUploadSummary> findTopByUserIdOrderByUploadedAtDesc(Long userId);
    
    /**
     * Find all upload summaries for a user ordered by upload date descending
     */
    List<ExcelUploadSummary> findByUserIdOrderByUploadedAtDesc(Long userId);
    
    /**
     * Find upload summary by filename and user
     */
    Optional<ExcelUploadSummary> findByFileNameAndUserId(String fileName, Long userId);
    
    /**
     * Count total uploads for a user
     */
    long countByUserId(Long userId);
}