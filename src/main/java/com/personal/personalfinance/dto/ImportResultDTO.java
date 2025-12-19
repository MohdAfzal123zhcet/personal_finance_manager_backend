package com.personal.personalfinance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportResultDTO {
    
    private String fileName;
    private String bankName;
    private String accountNumber;
    private int totalRecords;
    private int importedRecords;
    private int duplicateRecords;
    private int failedRecords;
    private LocalDateTime importedAt;
    private List<String> errors;
    private String message;
}