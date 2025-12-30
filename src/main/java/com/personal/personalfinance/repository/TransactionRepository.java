package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    // Check if an active (non-deleted) transaction exists with the given hash
    @Query("SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END FROM Transaction t WHERE t.transactionHash = :hash AND t.isDeleted = false")
    boolean existsByTransactionHash(@Param("hash") String transactionHash);

    // Find existing active (non-deleted) transaction hashes - for batch duplicate detection
    @Query("SELECT t.transactionHash FROM Transaction t WHERE t.transactionHash IN :hashes AND t.isDeleted = false")
    Set<String> findExistingTransactionHashes(@Param("hashes") Set<String> hashes);

    // Filter by account - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.account.id = :accountId AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByAccountId(@Param("accountId") Long accountId);

    // User-filtered methods - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdOrderByTransactionDateTimeDesc(@Param("userId") Long userId);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.account.id = :accountId AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndAccountIdOrderByTransactionDateTimeDesc(@Param("userId") Long userId, @Param("accountId") Long accountId);

    // Period filtering - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndTransactionDateYear(@Param("userId") Long userId, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndTransactionDateMonth(@Param("userId") Long userId, @Param("month") Integer month);

    // Financial year filtering (Indian FY: April 1 to March 31) - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.transactionDateTime >= :startDate AND t.transactionDateTime <= :endDate AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndFinancialYear(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    // Search methods - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCase(@Param("userId") Long userId, @Param("description") String description);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndAmountBetween(@Param("userId") Long userId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCaseAndAmountBetween(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    // Search with date filtering - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCaseAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("description") String description, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    // Category filtering - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryId(@Param("userId") Long userId, @Param("categoryId") Long categoryId);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNull(@Param("userId") Long userId);

    // Category filtering with description search - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCase(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("description") String description);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCase(@Param("userId") Long userId, @Param("description") String description);

    // Category filtering with amount range - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndAmountBetween(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndAmountBetween(@Param("userId") Long userId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    // Category filtering with description and amount range - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCaseAndAmountBetween(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCaseAndAmountBetween(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    // Category filtering with date filtering - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("month") Integer month, @Param("year") Integer year);

    // Comprehensive category filtering with all parameters - active transactions only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);
}
