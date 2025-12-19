package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.ColumnMapping;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ColumnMappingRepository extends JpaRepository<ColumnMapping, Long> {

    // Find mapping for specific user and account
    Optional<ColumnMapping> findByUserAndAccountAndIsActiveTrue(User user, Account account);

    // Find mapping by account only (for preview API)
    Optional<ColumnMapping> findByAccountAndIsActiveTrue(Account account);

    // Check if mapping exists for user and account
    boolean existsByUserAndAccount(User user, Account account);

    // Find all mappings for a user (including global templates)
    @Query("SELECT cm FROM ColumnMapping cm WHERE cm.user = :user OR cm.isGlobalTemplate = true ORDER BY cm.templateName")
    List<ColumnMapping> findByUserIncludingGlobalTemplates(@Param("user") User user);

    // Find global templates
    List<ColumnMapping> findByIsGlobalTemplateTrueAndIsActiveTrue();

    // Find user's personal templates
    List<ColumnMapping> findByUserAndIsGlobalTemplateFalseAndIsActiveTrue(User user);

    // Find by template name for a user
    Optional<ColumnMapping> findByUserAndTemplateNameAndIsActiveTrue(User user, String templateName);

    // Check if template name exists for user
    boolean existsByUserAndTemplateNameAndIsActiveTrue(User user, String templateName);

    // Search templates by name pattern
    @Query("SELECT cm FROM ColumnMapping cm WHERE " +
           "(cm.user = :user OR cm.isGlobalTemplate = true) AND " +
           "cm.isActive = true AND " +
           "LOWER(cm.templateName) LIKE LOWER(CONCAT('%', :searchTerm, '%')) " +
           "ORDER BY cm.templateName")
    List<ColumnMapping> searchByTemplateName(@Param("user") User user, @Param("searchTerm") String searchTerm);

    // Count active mappings for user
    long countByUserAndIsActiveTrue(User user);
}