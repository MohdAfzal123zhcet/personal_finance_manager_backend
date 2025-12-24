package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @Query("""
    select coalesce(sum(t.creditAmount), 0)
    from Transaction t
    where t.user.id = :userId
""")
    BigDecimal sumDepositsForUser(@Param("userId") Long userId);


    @Query("""
    select coalesce(sum(t.debitAmount), 0)
    from Transaction t
    where t.user.id = :userId
""")
    BigDecimal sumWithdrawalsForUser(@Param("userId") Long userId);



    long countByUserIdAndIsDeletedFalse(Long userId);


    @Query("""
SELECT t.transactionHash
FROM Transaction t
WHERE t.transactionHash IN :transactionHashes
AND t.isDeleted = false
""")
    Set<String> findExistingActiveTransactionHashes(
            @Param("transactionHashes") Set<String> transactionHashes
    );




    Optional<Transaction> findByTransactionHash(String transactionHash);

    boolean existsByTransactionHash(String transactionHash);

    @Query("SELECT t.transactionHash FROM Transaction t WHERE t.transactionHash IN :hashes")
    Set<String> findExistingTransactionHashes(@Param("hashes") Set<String> hashes);

    List<Transaction> findByAccountId(Long accountId);

    List<Transaction> findByAccountIdAndTransactionDateTimeBetween(
            Long accountId,
            LocalDateTime startDateTime,
            LocalDateTime endDateTime);

    // User-filtered methods
    List<Transaction> findByUserIdOrderByTransactionDateTimeDesc(Long userId);

    List<Transaction> findByUserIdAndAccountIdOrderByTransactionDateTimeDesc(Long userId, Long accountId);


    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    List<Transaction> findByUserIdAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    List<Transaction> findByUserIdAndTransactionDateYear(@Param("userId") Long userId, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND t.isDeleted = false")
    List<Transaction> findByUserIdAndTransactionDateMonth(@Param("userId") Long userId, @Param("month") Integer month);

    // Financial year filtering (Indian FY: April 1 to March 31)
    // FY 2024-2025 means: April 1, 2024 to March 31, 2025
    // Using explicit date range for more precise filtering
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND " +
            "t.transactionDateTime >= :startDate AND t.transactionDateTime <= :endDate AND t.isDeleted = false " +
            "ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndFinancialYear(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    // Legacy methods (keeping for backward compatibility)
    @Query("SELECT t FROM Transaction t WHERE EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    List<Transaction> findByTransactionDateMonthAndYear(@Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    List<Transaction> findByTransactionDateYear(@Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE EXTRACT(MONTH FROM t.transactionDateTime) = :month AND t.isDeleted = false ")
    List<Transaction> findByTransactionDateMonth(@Param("month") Integer month);

    // User-specific search methods
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND t.isDeleted = false")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCase(@Param("userId") Long userId, @Param("description") String description);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false")
    List<Transaction> findByUserIdAndAmountBetween(@Param("userId") Long userId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCaseAndAmountBetween(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    // Search with date filtering
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCaseAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("description") String description, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    List<Transaction> findByUserIdAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ")
    List<Transaction> findByUserIdAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    // Category filtering methods
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryId(@Param("userId") Long userId, @Param("categoryId") Long categoryId);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNull(@Param("userId") Long userId);

    // Category filtering with description search
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC ")
    List<Transaction> findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCase(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("description") String description);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCase(@Param("userId") Long userId, @Param("description") String description);

    // Category filtering with amount range
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndAmountBetween(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndAmountBetween(@Param("userId") Long userId, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    // Category filtering with description and amount range
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCaseAndAmountBetween(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCaseAndAmountBetween(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount);

    // Category filtering with date filtering
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false  ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("month") Integer month, @Param("year") Integer year);

    // Comprehensive category filtering with all parameters
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category.id = :categoryId AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year  AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIdAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.category IS NULL AND (LOWER(t.description) LIKE LOWER(CONCAT('%', :description, '%')) OR LOWER(t.remarks) LIKE LOWER(CONCAT('%', :description, '%'))) AND (t.debitAmount BETWEEN :minAmount AND :maxAmount OR t.creditAmount BETWEEN :minAmount AND :maxAmount) AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    List<Transaction> findByUserIdAndCategoryIsNullAndDescriptionContainingIgnoreCaseAndAmountBetweenAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("description") String description, @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount, @Param("month") Integer month, @Param("year") Integer year);

    // Method to find the latest transaction date for a specific account
    @Query("SELECT MAX(DATE(t.transactionDateTime)) FROM Transaction t WHERE t.account.id = :accountId AND t.isDeleted = false")
    Optional<LocalDate> findLatestTransactionDateByAccountId(@Param("accountId") Long accountId);

    // ==================== PAGINATED QUERIES FOR PERFORMANCE ====================

    // Paginated: Get all transactions for user
    Page<Transaction> findByUserIdOrderByTransactionDateTimeDesc(Long userId, Pageable pageable);

    // Paginated: Get transactions by user and account
    Page<Transaction> findByUserIdAndAccountIdOrderByTransactionDateTimeDesc(Long userId, Long accountId, Pageable pageable);

    // Paginated: Get transactions by user, month and year
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    Page<Transaction> findByUserIdAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("month") Integer month, @Param("year") Integer year, Pageable pageable);

    // Paginated: Get transactions by financial year date range
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND t.transactionDateTime >= :startDate AND t.transactionDateTime <= :endDate AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    Page<Transaction> findByUserIdAndFinancialYear(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate, Pageable pageable);

    // Paginated: Get transactions by user and year only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    Page<Transaction> findByUserIdAndTransactionDateYear(@Param("userId") Long userId, @Param("year") Integer year, Pageable pageable);

    // Paginated: Get transactions by user and month only
    @Query("SELECT t FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND t.isDeleted = false ORDER BY t.transactionDateTime DESC")
    Page<Transaction> findByUserIdAndTransactionDateMonth(@Param("userId") Long userId, @Param("month") Integer month, Pageable pageable);

    // Count total transactions for user (for pagination info)
    long countByUserId(Long userId);

    // Count transactions by user and period
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.user.id = :userId AND EXTRACT(MONTH FROM t.transactionDateTime) = :month AND EXTRACT(YEAR FROM t.transactionDateTime) = :year AND t.isDeleted = false")
    long countByUserIdAndTransactionDateMonthAndYear(@Param("userId") Long userId, @Param("month") Integer month, @Param("year") Integer year);
}