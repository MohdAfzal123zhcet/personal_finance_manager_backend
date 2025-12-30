package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.TransactionCategorizationPattern;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionCategorizationPatternRepository extends JpaRepository<TransactionCategorizationPattern, Long> {
    
    /**
     * Find pattern by user and keyword (exact match)
     */
    Optional<TransactionCategorizationPattern> findByUser_IdAndKeyword(Long userId, String keyword);
    
    /**
     * Find all patterns for a user
     */
    List<TransactionCategorizationPattern> findByUser_IdOrderByKeywordAsc(Long userId);
    
    /**
     * Find pattern by keyword (case-insensitive) for a user
     */
    @Query("SELECT p FROM TransactionCategorizationPattern p WHERE p.user.id = :userId AND LOWER(p.keyword) = LOWER(:keyword)")
    Optional<TransactionCategorizationPattern> findByUserIdAndKeywordIgnoreCase(@Param("userId") Long userId, @Param("keyword") String keyword);
    
    /**
     * Find patterns that match any of the provided keywords for a user
     */
    @Query("SELECT p FROM TransactionCategorizationPattern p WHERE p.user.id = :userId AND LOWER(p.keyword) IN :keywords")
    List<TransactionCategorizationPattern> findByUserIdAndKeywordInIgnoreCase(@Param("userId") Long userId, @Param("keywords") List<String> keywords);
    
    /**
     * Check if pattern exists for user and keyword
     */
    boolean existsByUser_IdAndKeyword(Long userId, String keyword);
    
    /**
     * Count patterns for a user
     */
    long countByUser_Id(Long userId);
    
    /**
     * Find patterns by category for a user
     */
    List<TransactionCategorizationPattern> findByUser_IdAndCategory_Id(Long userId, Long categoryId);
    
    /**
     * Delete patterns by category (when category is deleted)
     */
    void deleteByCategory_Id(Long categoryId);
    
    /**
     * Delete pattern by user and keyword
     */
    void deleteByUser_IdAndKeyword(Long userId, String keyword);
}