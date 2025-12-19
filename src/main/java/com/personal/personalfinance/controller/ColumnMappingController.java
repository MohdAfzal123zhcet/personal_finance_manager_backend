package com.personal.personalfinance.controller;

import com.personal.personalfinance.dto.ColumnMappingDTO;
import com.personal.personalfinance.service.ColumnMappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/column-mappings")
@RequiredArgsConstructor
public class ColumnMappingController {
    
    
    private final ColumnMappingService columnMappingService;
    
    @GetMapping
    public ResponseEntity<List<ColumnMappingDTO>> getAllUserColumnMappings() {
        try {
            List<ColumnMappingDTO> mappings = columnMappingService.getUserColumnMappings();
            return ResponseEntity.ok(mappings);
        } catch (Exception e) {
            System.out.println("Error fetching user column mappings: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    
    @GetMapping("/{id}")
    public ResponseEntity<ColumnMappingDTO> getColumnMappingById(@PathVariable Long id) {
        try {
            Optional<ColumnMappingDTO> mapping = columnMappingService.getColumnMappingById(id);
            return mapping.map(ResponseEntity::ok)
                          .orElse(ResponseEntity.notFound().build());
        } catch (IllegalArgumentException e) {
            System.out.println("Access denied to column mapping " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        } catch (Exception e) {
            System.out.println("Error fetching column mapping with ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @PostMapping
    public ResponseEntity<?> createColumnMapping(@RequestBody ColumnMappingDTO columnMappingDTO,
                                               @RequestParam(required = false) Long accountId) {
        System.out.println("Creating new column mapping template: " + columnMappingDTO.getTemplateName());
        if (accountId != null) {
            System.out.println("  - For account ID: " + accountId);
        }
        
        try {
            // Validate required fields
            if (columnMappingDTO.getTemplateName() == null || columnMappingDTO.getTemplateName().trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "Template name is required"));
            }
            
            if (columnMappingDTO.getFieldMappings() == null || !columnMappingDTO.isComplete()) {
                return ResponseEntity.badRequest().body(Map.of("error", 
                    "Field mappings are incomplete. Required: Transaction Date, Description, and at least one Amount field"));
            }
            
            ColumnMappingDTO createdMapping;
            if (accountId != null) {
                createdMapping = columnMappingService.createOrUpdateAccountMapping(accountId, columnMappingDTO);
            } else {
                createdMapping = columnMappingService.createColumnMapping(columnMappingDTO, accountId);
            }
            return ResponseEntity.status(HttpStatus.CREATED).body(createdMapping);
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid column mapping creation request: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error creating column mapping: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to create column mapping: " + e.getMessage()));
        }
    }
    
    @PutMapping("/{id}")
    public ResponseEntity<?> updateColumnMapping(@PathVariable Long id, @RequestBody ColumnMappingDTO columnMappingDTO,
                                               @RequestParam(required = false) Long accountId) {
        System.out.println("Updating column mapping template with ID: " + id);
        if (accountId != null) {
            System.out.println("  - For account ID: " + accountId);
        }
        System.out.println("🔍 DEBUG Incoming request payload:");
        System.out.println("  - Template name: '" + columnMappingDTO.getTemplateName() + "'");
        System.out.println("  - Field mappings: " + columnMappingDTO.getFieldMappings());
        System.out.println("  - Date formats: " + columnMappingDTO.getDateFormats());
        System.out.println("  - Header row index: " + columnMappingDTO.getHeaderRowIndex());
        System.out.println("  - Data start row index: " + columnMappingDTO.getDataStartRowIndex());
        
        try {
            // Validate required fields
            if (columnMappingDTO.getTemplateName() == null || columnMappingDTO.getTemplateName().trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "Template name is required"));
            }
            
            if (columnMappingDTO.getFieldMappings() == null || !columnMappingDTO.isComplete()) {
                return ResponseEntity.badRequest().body(Map.of("error", 
                    "Field mappings are incomplete. Required: Transaction Date, Description, and at least one Amount field"));
            }
            
            ColumnMappingDTO updatedMapping = columnMappingService.updateColumnMapping(id, columnMappingDTO);
            return ResponseEntity.ok(updatedMapping);
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid column mapping update request for ID " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating column mapping with ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update column mapping: " + e.getMessage()));
        }
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteColumnMapping(@PathVariable Long id) {
        System.out.println("Deleting column mapping template with ID: " + id);
        
        try {
            columnMappingService.deleteColumnMapping(id);
            return ResponseEntity.ok(Map.of("message", "Column mapping deleted successfully"));
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid column mapping deletion request for ID " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error deleting column mapping with ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to delete column mapping: " + e.getMessage()));
        }
    }
    
    @GetMapping("/search")
    public ResponseEntity<List<ColumnMappingDTO>> searchColumnMappings(@RequestParam String q) {
        try {
            List<ColumnMappingDTO> mappings = columnMappingService.searchColumnMappings(q);
            return ResponseEntity.ok(mappings);
        } catch (Exception e) {
            System.out.println("Error searching column mappings with term: " + q + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    
    // Note: Bank-specific preset endpoints removed to support fully generic user-driven mapping
    // Users now create their own templates through auto-detection or manual configuration
    
    @GetMapping("/account/{accountId}")
    public ResponseEntity<ColumnMappingDTO> getColumnMappingForAccount(@PathVariable Long accountId) {
        try {
            Optional<ColumnMappingDTO> mapping = columnMappingService.getColumnMappingForAccount(accountId);
            return mapping.map(ResponseEntity::ok)
                          .orElse(ResponseEntity.notFound().build());
        } catch (IllegalArgumentException e) {
            System.out.println("Access denied to account mapping " + accountId + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        } catch (Exception e) {
            System.out.println("Error fetching column mapping for account " + accountId + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/field-options")
    public ResponseEntity<FieldOptionsResponse> getFieldOptions() {
        try {
            FieldOptionsResponse response = new FieldOptionsResponse();
            response.setAvailableFields(ColumnMappingDTO.getAvailableFields());
            response.setFieldDisplayNames(ColumnMappingDTO.getFieldDisplayNames());
            response.setFieldDescriptions(ColumnMappingDTO.getFieldDescriptions());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            System.out.println("Error fetching field options: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    // Response DTOs
    public static class FieldOptionsResponse {
        private String[] availableFields;
        private Map<String, String> fieldDisplayNames;
        private Map<String, String> fieldDescriptions;
        
        public String[] getAvailableFields() { return availableFields; }
        public void setAvailableFields(String[] availableFields) { this.availableFields = availableFields; }
        
        public Map<String, String> getFieldDisplayNames() { return fieldDisplayNames; }
        public void setFieldDisplayNames(Map<String, String> fieldDisplayNames) { this.fieldDisplayNames = fieldDisplayNames; }
        
        public Map<String, String> getFieldDescriptions() { return fieldDescriptions; }
        public void setFieldDescriptions(Map<String, String> fieldDescriptions) { this.fieldDescriptions = fieldDescriptions; }
    }
}