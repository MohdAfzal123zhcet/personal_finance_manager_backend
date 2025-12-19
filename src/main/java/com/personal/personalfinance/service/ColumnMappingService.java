package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.ColumnMappingDTO;
import com.personal.personalfinance.entity.Account;
import com.personal.personalfinance.entity.ColumnMapping;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.repository.ColumnMappingRepository;
import com.personal.personalfinance.repository.UserRepository;
import com.personal.personalfinance.util.AuthUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ColumnMappingService {
    
    
    private final ColumnMappingRepository columnMappingRepository;
    private final UserRepository userRepository;
    private final AccountService accountService;
    private final AuthUtils authUtils;
    
    private User getCurrentUser() {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User must be authenticated");
        }
        return userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + userId));
    }
    
    @Transactional
    public ColumnMappingDTO createColumnMapping(ColumnMappingDTO dto) {
        return createColumnMapping(dto, null);
    }

    @Transactional
    public ColumnMappingDTO createColumnMapping(ColumnMappingDTO dto, Long accountId) {
        User user = getCurrentUser();
        System.out.println("🔍 DEBUG ColumnMappingService.createColumnMapping called:");
        System.out.println("  - Template name: '" + dto.getTemplateName() + "'");
        System.out.println("  - User ID: " + user.getId());
        System.out.println("  - Account ID: " + accountId);
        System.out.println("  - Save as template: " + dto.getSaveAsTemplate());
        System.out.println("  - Field mappings size: " + (dto.getFieldMappings() != null ? dto.getFieldMappings().size() : "null"));
        
        // Check if user wants to save as template
        if (dto.getSaveAsTemplate() == null || !dto.getSaveAsTemplate()) {
            System.out.println("🚫 Save as template is FALSE or NULL - skipping template creation");
            return dto; // Return the DTO without saving to database
        }
        
        // If accountId is provided, use account-specific logic to handle the unique constraint
        if (accountId != null) {
            System.out.println("🔍 DEBUG Account ID provided - using account-specific template logic");
            return createOrUpdateAccountMapping(accountId, dto);
        }
        
        ColumnMapping entity;
        boolean isUpdate = false;
        
        // Check if template exists and update it, otherwise create new
        System.out.println("🔍 DEBUG Checking for existing template with name '" + dto.getTemplateName() + "'");
        Optional<ColumnMapping> existingTemplate = columnMappingRepository.findByUserAndTemplateNameAndIsActiveTrue(user, dto.getTemplateName());
        if (existingTemplate.isPresent()) {
            entity = existingTemplate.get();
            isUpdate = true;
            System.out.println("✅ Found existing template with ID: " + existingTemplate.get().getId() + " - will UPDATE");
        } else {
            entity = new ColumnMapping();
            System.out.println("✅ No existing template found - will CREATE new");
        }
        entity.setTemplateName(dto.getTemplateName());
        entity.setDescription(dto.getDescription());
        entity.setFieldMappings(dto.getFieldMappings());
        entity.setDateFormats(dto.getDateFormats());
        entity.setHeaderRowIndex(dto.getHeaderRowIndex() != null ? dto.getHeaderRowIndex() : 0);
        entity.setDataStartRowIndex(dto.getDataStartRowIndex() != null ? dto.getDataStartRowIndex() : 1);
        entity.setIsGlobalTemplate(dto.getIsGlobalTemplate() != null ? dto.getIsGlobalTemplate() : false);
        entity.setIsActive(true);
        
        // Only set user for new entities (not for updates)
        if (!isUpdate) {
            entity.setUser(user);
        }

        // Note: account should be null for general templates (not account-specific)
        
        
        System.out.println("🔍 DEBUG About to save entity to database:");
        System.out.println("  - Entity ID before save: " + entity.getId());
        System.out.println("  - Template name: '" + entity.getTemplateName() + "'");
        System.out.println("  - isUpdate: " + isUpdate);
        System.out.println("  - Current updatedAt: " + entity.getUpdatedAt());
        
        // For updates, explicitly update timestamp to ensure change detection
        if (isUpdate) {
            entity.updateTimestamp();
            System.out.println("  - Updated timestamp to: " + entity.getUpdatedAt());
        }
        
        ColumnMapping savedEntity = columnMappingRepository.save(entity);
        
        System.out.println("🔍 DEBUG Entity saved to database:");
        System.out.println("  - Saved entity ID: " + savedEntity.getId());
        System.out.println("  - Saved template name: '" + savedEntity.getTemplateName() + "'");
        System.out.println("  - Final updatedAt timestamp: " + savedEntity.getUpdatedAt());
        System.out.println("  - Final createdAt timestamp: " + savedEntity.getCreatedAt());
        
        if (isUpdate) {
            System.out.println("✅ SUCCESS Updated column mapping template '" + savedEntity.getTemplateName() + "' with ID: " + savedEntity.getId());
        } else {
            System.out.println("✅ SUCCESS Created column mapping template '" + savedEntity.getTemplateName() + "' with ID: " + savedEntity.getId());
        }

        return convertToDTO(savedEntity);
    }

    public Optional<ColumnMappingDTO> getColumnMappingForAccount(Long accountId) {
        User user = getCurrentUser();
        Optional<Account> accountOpt = accountService.getAccountById(accountId);

        if (accountOpt.isEmpty()) {
            throw new IllegalArgumentException("Account not found with ID: " + accountId);
        }
        Account account = accountOpt.get();
        if (!account.getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException("Access denied to account: " + accountId);
        }

        Optional<ColumnMapping> mapping = columnMappingRepository.findByUserAndAccountAndIsActiveTrue(user, account);
        return mapping.map(this::convertToDTO);
    }

    @Transactional
    public ColumnMappingDTO createOrUpdateAccountMapping(Long accountId, ColumnMappingDTO dto) {
        User user = getCurrentUser();
        Optional<Account> accountOpt = accountService.getAccountById(accountId);

        if (accountOpt.isEmpty()) {
            throw new IllegalArgumentException("Account not found with ID: " + accountId);
        }
        Account account = accountOpt.get();
        if (!account.getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException("Access denied to account: " + accountId);
        }

        // Check if mapping already exists for this account
        Optional<ColumnMapping> existingMapping = columnMappingRepository.findByUserAndAccountAndIsActiveTrue(user, account);

        ColumnMapping entity;
        if (existingMapping.isPresent()) {
            // Update existing mapping
            entity = existingMapping.get();
        } else {
            // Create new mapping
            entity = new ColumnMapping();
            entity.setUser(user);
            entity.setAccount(account);
        }

        // Set/update fields
        entity.setTemplateName(dto.getTemplateName() != null ? dto.getTemplateName() : "Account Template");
        entity.setDescription(dto.getDescription());
        entity.setFieldMappings(dto.getFieldMappings());
        entity.setDateFormats(dto.getDateFormats());
        entity.setHeaderRowIndex(dto.getHeaderRowIndex() != null ? dto.getHeaderRowIndex() : 0);
        entity.setDataStartRowIndex(dto.getDataStartRowIndex() != null ? dto.getDataStartRowIndex() : 1);
        entity.setIsGlobalTemplate(false); // Account-specific mappings are not global
        entity.setIsActive(true);

        if (existingMapping.isPresent()) {
            entity.updateTimestamp();
        }

        ColumnMapping savedEntity = columnMappingRepository.save(entity);
        return convertToDTO(savedEntity);
    }
    
    public List<ColumnMappingDTO> getUserColumnMappings() {
        User user = getCurrentUser();
        System.out.println("Fetching column mappings for user: " + user.getId());
        
        List<ColumnMapping> mappings = columnMappingRepository.findByUserIncludingGlobalTemplates(user);
        return mappings.stream().map(this::convertToDTO).collect(Collectors.toList());
    }
    
    
    public Optional<ColumnMappingDTO> getColumnMappingById(Long id) {
        User user = getCurrentUser();
        
        Optional<ColumnMapping> mapping = columnMappingRepository.findById(id);
        
        if (mapping.isPresent()) {
            ColumnMapping entity = mapping.get();
            
            // Check if user has access to this mapping
            if (!entity.getUser().getId().equals(user.getId()) && !entity.getIsGlobalTemplate()) {
                throw new IllegalArgumentException("Access denied to this column mapping");
            }
            
            return Optional.of(convertToDTO(entity));
        }
        
        return Optional.empty();
    }
    
    @Transactional
    public ColumnMappingDTO updateColumnMapping(Long id, ColumnMappingDTO dto) {
        User user = getCurrentUser();
        
        ColumnMapping entity = columnMappingRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Column mapping not found with ID: " + id));
        
        // Only owner can update (not global templates)
        if (!entity.getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException("You can only update your own column mapping templates");
        }
        
        // Check if new template name conflicts (excluding current mapping)
        if (!entity.getTemplateName().equals(dto.getTemplateName())) {
            if (columnMappingRepository.existsByUserAndTemplateNameAndIsActiveTrue(user, dto.getTemplateName())) {
                throw new IllegalArgumentException("A template with name '" + dto.getTemplateName() + "' already exists");
            }
        }
        
        System.out.println("🔍 DEBUG Before updating entity fields:");
        System.out.println("  - Current updatedAt: " + entity.getUpdatedAt());
        System.out.println("  - Current fieldMappings: " + entity.getFieldMappings());
        System.out.println("  - Current dateFormats: " + entity.getDateFormats());
        System.out.println("  - Incoming fieldMappings: " + dto.getFieldMappings());
        System.out.println("  - Incoming dateFormats: " + dto.getDateFormats());
        
        // Update fields
        entity.setTemplateName(dto.getTemplateName());
        entity.setDescription(dto.getDescription());
        
        // Update field mappings with detailed logging
        System.out.println("🔍 DEBUG Setting fieldMappings to: " + dto.getFieldMappings());
        entity.setFieldMappings(dto.getFieldMappings());
        System.out.println("  - Entity fieldMappings after set: " + entity.getFieldMappings());
        
        // Update date formats with detailed logging
        System.out.println("🔍 DEBUG Setting dateFormats to: " + dto.getDateFormats());
        entity.setDateFormats(dto.getDateFormats());
        System.out.println("  - Entity dateFormats after set: " + entity.getDateFormats());
        
        entity.setHeaderRowIndex(dto.getHeaderRowIndex() != null ? dto.getHeaderRowIndex() : 0);
        entity.setDataStartRowIndex(dto.getDataStartRowIndex() != null ? dto.getDataStartRowIndex() : 1);
        
        // Explicitly update timestamp to ensure change detection
        entity.updateTimestamp();
        System.out.println("  - Updated timestamp to: " + entity.getUpdatedAt());
        
        
        System.out.println("🔍 DEBUG About to save entity to database:");
        System.out.println("  - Entity fieldMappings before save: " + entity.getFieldMappings());
        System.out.println("  - Entity dateFormats before save: " + entity.getDateFormats());
        
        ColumnMapping savedEntity = columnMappingRepository.save(entity);
        System.out.println("✅ SUCCESS Updated column mapping template with ID: " + savedEntity.getId());
        System.out.println("  - Final updatedAt timestamp: " + savedEntity.getUpdatedAt());
        System.out.println("  - Final fieldMappings: " + savedEntity.getFieldMappings());
        System.out.println("  - Final dateFormats: " + savedEntity.getDateFormats());
        
        return convertToDTO(savedEntity);
    }
    
    @Transactional
    public void deleteColumnMapping(Long id) {
        User user = getCurrentUser();
        
        ColumnMapping entity = columnMappingRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Column mapping not found with ID: " + id));
        
        // Only owner can delete (not global templates)
        if (!entity.getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException("You can only delete your own column mapping templates");
        }
        
        // Soft delete
        entity.setIsActive(false);
        columnMappingRepository.save(entity);
        
        System.out.println("Soft deleted column mapping template with ID: " + id);
    }
    
    public List<ColumnMappingDTO> searchColumnMappings(String searchTerm) {
        User user = getCurrentUser();
        
        List<ColumnMapping> mappings = columnMappingRepository.searchByTemplateName(user, searchTerm);
        return mappings.stream().map(this::convertToDTO).collect(Collectors.toList());
    }
    
    
    private ColumnMappingDTO convertToDTO(ColumnMapping entity) {
        ColumnMappingDTO.ColumnMappingDTOBuilder builder = ColumnMappingDTO.builder()
            .id(entity.getId())
            .templateName(entity.getTemplateName())
            .description(entity.getDescription())
            .fieldMappings(entity.getFieldMappings())
            .dateFormats(entity.getDateFormats())
            .headerRowIndex(entity.getHeaderRowIndex())
            .dataStartRowIndex(entity.getDataStartRowIndex())
            .isGlobalTemplate(entity.getIsGlobalTemplate())
            .isActive(entity.getIsActive())
            .createdAt(entity.getCreatedAt())
            .updatedAt(entity.getUpdatedAt());

        // Add account information if available
        if (entity.getAccount() != null) {
            builder.accountId(entity.getAccount().getId())
                   .accountName(entity.getAccount().getName())
                   .accountNumber(entity.getAccount().getAccountNumber());
        }

        return builder.build();
    }
    
    // Note: Hardcoded templates removed to support fully generic user-driven mapping
    // All column mappings are now determined by auto-detection or user selection
}