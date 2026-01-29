package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.SpendCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategoryRepository extends JpaRepository<SpendCategory, Long> {

    /**
     * Find all active categories ordered by display order
     */
    List<SpendCategory> findByIsActiveTrueOrderByDisplayOrderAsc();
    
    // User-filtered methods
    List<SpendCategory> findByUserIdAndIsActiveTrueOrderByDisplayOrderAsc(Long userId);
    List<SpendCategory> findByUserIdOrderByDisplayOrderAsc(Long userId);
    List<SpendCategory> findAllByOrderByDisplayOrderAsc();
    List<SpendCategory> findByUser_IdAndIsActiveTrue(Long userId);
    
    @Query("SELECT c FROM SpendCategory c WHERE c.user.id = :userId AND LOWER(c.name) = LOWER(:name) AND c.isActive = true")
    Optional<SpendCategory> findByUserIdAndNameIgnoreCase(@Param("userId") Long userId, @Param("name") String name);
    
    @Query("SELECT COUNT(c) > 0 FROM SpendCategory c WHERE c.user.id = :userId AND LOWER(c.name) = LOWER(:name) AND c.isActive = true AND c.id != :excludeId")
    boolean existsByUserIdAndNameIgnoreCaseAndIdNot(@Param("userId") Long userId, @Param("name") String name, @Param("excludeId") Long excludeId);
    
    @Query("SELECT COUNT(c) > 0 FROM SpendCategory c WHERE c.user.id = :userId AND LOWER(c.name) = LOWER(:name) AND c.isActive = true")
    boolean existsByUserIdAndNameIgnoreCase(@Param("userId") Long userId, @Param("name") String name);
    
    @Query("SELECT COALESCE(MAX(c.displayOrder), 0) FROM SpendCategory c WHERE c.user.id = :userId AND c.isActive = true")
    Integer findMaxDisplayOrderByUserId(@Param("userId") Long userId);
    
    long countByUserIdAndIsActiveTrue(Long userId);
    
    /**
     * Find category by name (case insensitive) - Legacy
     */
    @Query("SELECT c FROM SpendCategory c WHERE LOWER(c.name) = LOWER(:name) AND c.isActive = true")
    Optional<SpendCategory> findByNameIgnoreCase(@Param("name") String name);
    
    /**
     * Check if category name exists (case insensitive, excluding specific ID) - Legacy
     */
    @Query("SELECT COUNT(c) > 0 FROM SpendCategory c WHERE LOWER(c.name) = LOWER(:name) AND c.isActive = true AND c.id != :excludeId")
    boolean existsByNameIgnoreCaseAndIdNot(@Param("name") String name, @Param("excludeId") Long excludeId);
    
    /**
     * Check if category name exists (case insensitive) - Legacy
     */
    @Query("SELECT COUNT(c) > 0 FROM SpendCategory c WHERE LOWER(c.name) = LOWER(:name) AND c.isActive = true")
    boolean existsByNameIgnoreCase(@Param("name") String name);
    
    /**
     * Get maximum display order - Legacy
     */
    @Query("SELECT COALESCE(MAX(c.displayOrder), 0) FROM SpendCategory c WHERE c.isActive = true")
    Integer findMaxDisplayOrder();
    
    /**
     * Count active categories
     */
    long countByIsActiveTrue();
}