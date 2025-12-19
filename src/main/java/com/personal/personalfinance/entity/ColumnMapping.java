package com.personal.personalfinance.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.hibernate.annotations.CreationTimestamp;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "column_mappings",
       indexes = {
           @Index(name = "idx_template_name", columnList = "template_name"),
           @Index(name = "idx_is_global_template", columnList = "is_global_template"),
           @Index(name = "idx_account_id", columnList = "account_id")
       },
       uniqueConstraints = {
           @UniqueConstraint(name = "uk_user_account_mapping",
                           columnNames = {"user_id", "account_id"})
       })
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ColumnMapping {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "template_name", nullable = false, length = 100)
    private String templateName;
    
    @Column(name = "description", length = 255)
    private String description;
    
    @Lob
    @Column(name = "field_mappings_json")
    private String fieldMappingsJson;
    
    @Lob
    @Column(name = "date_formats_json")
    private String dateFormatsJson;
    
    @Column(name = "header_row_index")
    private Integer headerRowIndex = 0; // Row index containing headers
    
    @Column(name = "data_start_row_index")
    private Integer dataStartRowIndex = 1; // Row index where data starts
    
    @Column(name = "is_global_template")
    private Boolean isGlobalTemplate = false; // Available to all users
    
    @Column(name = "is_active")
    private Boolean isActive = true;
    
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = true)
    @JsonIgnore
    private Account account;
    
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    // Method to update timestamp (manages timestamp manually)
    public void updateTimestamp() {
        this.updatedAt = LocalDateTime.now();
        System.out.println("🔍 DEBUG updateTimestamp() called - set updatedAt to: " + this.updatedAt);
    }
    
    // JPA lifecycle methods to automatically manage timestamps
    @PrePersist
    protected void onCreate() {
        System.out.println("🔍 DEBUG @PrePersist onCreate() called");
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
            System.out.println("  - Set createdAt to: " + createdAt);
        }
        updateTimestamp();
    }
    
    @PreUpdate
    protected void onUpdate() {
        System.out.println("🔍 DEBUG @PreUpdate onUpdate() called");
        updateTimestamp();
        System.out.println("  - Current field mappings JSON: " + this.fieldMappingsJson);
        System.out.println("  - Current date formats JSON: " + this.dateFormatsJson);
    }
    
    private static final ObjectMapper objectMapper = new ObjectMapper();
    
    // Transient fields for Map objects
    @Transient
    private Map<String, Integer> fieldMappings;
    
    @Transient
    private Map<String, String> dateFormats;
    
    // JSON conversion methods
    public Map<String, Integer> getFieldMappings() {
        if (fieldMappings == null && fieldMappingsJson != null) {
            try {
                fieldMappings = objectMapper.readValue(fieldMappingsJson, 
                    new TypeReference<Map<String, Integer>>() {});
            } catch (Exception e) {
                fieldMappings = new HashMap<>();
            }
        }
        return fieldMappings;
    }
    
    public void setFieldMappings(Map<String, Integer> fieldMappings) {
        System.out.println("🔍 DEBUG ColumnMapping.setFieldMappings called with: " + fieldMappings);
        this.fieldMappings = fieldMappings;
        try {
            String jsonResult = fieldMappings != null ? 
                objectMapper.writeValueAsString(fieldMappings) : null;
            this.fieldMappingsJson = jsonResult;
            System.out.println("  - Successfully serialized to JSON: " + jsonResult);
        } catch (Exception e) {
            System.out.println("  - ERROR during JSON serialization: " + e.getMessage());
            this.fieldMappingsJson = "{}";
        }
    }
    
    public Map<String, String> getDateFormats() {
        if (dateFormats == null && dateFormatsJson != null) {
            try {
                dateFormats = objectMapper.readValue(dateFormatsJson, 
                    new TypeReference<Map<String, String>>() {});
            } catch (Exception e) {
                dateFormats = new HashMap<>();
            }
        }
        return dateFormats;
    }
    
    public void setDateFormats(Map<String, String> dateFormats) {
        System.out.println("🔍 DEBUG ColumnMapping.setDateFormats called with: " + dateFormats);
        this.dateFormats = dateFormats;
        try {
            String jsonResult = dateFormats != null ? 
                objectMapper.writeValueAsString(dateFormats) : null;
            this.dateFormatsJson = jsonResult;
            System.out.println("  - Successfully serialized to JSON: " + jsonResult);
        } catch (Exception e) {
            System.out.println("  - ERROR during JSON serialization: " + e.getMessage());
            this.dateFormatsJson = "{}";
        }
    }
    
    // Helper methods for field mappings
    public Integer getColumnIndex(String fieldName) {
        Map<String, Integer> mappings = getFieldMappings();
        return mappings != null ? mappings.get(fieldName) : null;
    }
    
    public String getDateFormat(String fieldName) {
        Map<String, String> formats = getDateFormats();
        if (formats != null && formats.containsKey(fieldName)) {
            return formats.get(fieldName);
        }
        // Default date formats
        return "dd/MM/yyyy"; // Default format
    }
    
    public boolean hasRequiredMappings() {
        Map<String, Integer> mappings = getFieldMappings();
        if (mappings == null) return false;

        // Check for required fields
        boolean hasDate = mappings.containsKey("transactionDate");
        boolean hasDescription = mappings.containsKey("description");

        // Support two amount mapping styles:
        // 1. Separate debit/credit columns (traditional Excel approach)
        // 2. Unified amount (PDF approach)
        boolean hasSeparateAmounts = mappings.containsKey("debitAmount") ||
                                   mappings.containsKey("creditAmount");
        boolean hasUnifiedAmount = mappings.containsKey("amount");

        boolean hasAmount = hasSeparateAmounts || hasUnifiedAmount;

        return hasDate && hasDescription && hasAmount;
    }
}