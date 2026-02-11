package com.personal.personalfinance.util;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.*;

import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Generates test Excel file with transaction descriptions that bypass
 * Layer 1 (keyword rules), Layer 2 (user patterns), and Layer 3 (basic patterns)
 * to test Gemini AI categorization at Layer 4.
 *
 * Run: java -cp target/classes;lib/* com.personal.personalfinance.util.GeminiTestDataGenerator
 */
public class GeminiTestDataGenerator {

    public static void main(String[] args) throws IOException {
        String outputPath = args.length > 0 ? args[0] : "gemini_test_transactions.xlsx";
        generateTestFile(outputPath);
        System.out.println("Generated test file: " + outputPath);
    }

    public static void generateTestFile(String outputPath) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Transactions");

            // Header style
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            // Headers matching the format the system auto-detects
            String[] headers = {"Transaction ID", "Date", "Description", "Amount (INR)", "Type", "Balance (INR)"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // Test transactions - descriptions carefully crafted to avoid ALL 500+ Layer 1 keywords
            // These use cryptic bank-style descriptions that only Gemini AI can interpret
            Object[][] transactions = {
                // Person-to-person transfers (no "transfer", "payment", "sent", "received" keywords)
                {"TXN5001", "2025-02-01", "NACH DR TPMS LIFECARE PVT LTD",                 2500.0, "Debit",  47500.0},
                {"TXN5002", "2025-02-01", "NACH CR COGNIZANT TECH SOLUTIONS LTD",          85000.0, "Credit", 132500.0},
                {"TXN5003", "2025-02-02", "POS 4226XXXXXXX1234 MARKS AND SPENCER MUM",      3450.0, "Debit",  129050.0},
                {"TXN5004", "2025-02-02", "NACH DR AEGON RELIG LIFEINS PREM",               1200.0, "Debit",  127850.0},
                {"TXN5005", "2025-02-03", "ECS DR MUTHOOT FINCORP GOLD LN",                 5600.0, "Debit",  122250.0},

                // Cryptic UPI/merchant descriptions
                {"TXN5006", "2025-02-03", "CR TRF ANITA DESAI VPA REF9876543",             15000.0, "Credit", 137250.0},
                {"TXN5007", "2025-02-04", "POS 5765XXXX9876 HAMLEYS PHOENIX MKT",           2100.0, "Debit",  135150.0},
                {"TXN5008", "2025-02-04", "NACH DR HDFC ERGO GIC PREM",                     3300.0, "Debit",  131850.0},
                {"TXN5009", "2025-02-05", "POS 8934XXXX5678 LENSKRT OPT STORE",             4500.0, "Debit",  127350.0},
                {"TXN5010", "2025-02-05", "NACH CR INFOSYS BPO LTD",                       72000.0, "Credit", 199350.0},

                // More obscure descriptions
                {"TXN5011", "2025-02-06", "CLG MICR DEP REF87654321 BR ANDHERI",            8000.0, "Credit", 207350.0},
                {"TXN5012", "2025-02-06", "NACH DR VOLTAS HOME APPL SERV",                  1800.0, "Debit",  205550.0},
                {"TXN5013", "2025-02-07", "POS 3312XXXX4567 ARCHIES GALLERY BLR",            950.0, "Debit",  204600.0},
                {"TXN5014", "2025-02-07", "SWIFT IN GBP CONV CR REF456",                   45000.0, "Credit", 249600.0},
                {"TXN5015", "2025-02-08", "NACH DR RELIGARE HLTH INS CORP",                 2750.0, "Debit",  246850.0},

                // Abbreviated descriptions that need AI to understand
                {"TXN5016", "2025-02-08", "POS 6678XXXX2345 TITAN EYE PLUS HYD",            5200.0, "Debit",  241650.0},
                {"TXN5017", "2025-02-09", "NACH DR TATA POWER SOLAR SYS",                   8500.0, "Debit",  233150.0},
                {"TXN5018", "2025-02-09", "CR TRF DEEPAK M VPA REF1234567",                 3000.0, "Credit", 236150.0},
                {"TXN5019", "2025-02-10", "POS 2245XXXX7890 WONDERLA AMUSEMNT",             1500.0, "Debit",  234650.0},
                {"TXN5020", "2025-02-10", "NACH DR ACKO GEN INS MOTOR PREM",                4200.0, "Debit",  230450.0},
            };

            double balance = 50000.0;
            for (int i = 0; i < transactions.length; i++) {
                Row row = sheet.createRow(i + 1);
                Object[] txn = transactions[i];
                row.createCell(0).setCellValue((String) txn[0]);  // Transaction ID
                row.createCell(1).setCellValue((String) txn[1]);  // Date
                row.createCell(2).setCellValue((String) txn[2]);  // Description
                row.createCell(3).setCellValue((Double) txn[3]);  // Amount
                row.createCell(4).setCellValue((String) txn[4]);  // Type
                row.createCell(5).setCellValue((Double) txn[5]);  // Balance
            }

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            try (FileOutputStream fos = new FileOutputStream(outputPath)) {
                workbook.write(fos);
            }

            System.out.println("=".repeat(60));
            System.out.println("  GEMINI TEST DATA - " + transactions.length + " transactions");
            System.out.println("=".repeat(60));
            System.out.println();
            System.out.println("These descriptions are designed to BYPASS:");
            System.out.println("  Layer 1: Pre-defined keyword rules");
            System.out.println("  Layer 2: Smart user patterns");
            System.out.println("  Layer 3: Basic pattern matching");
            System.out.println();
            System.out.println("Expected: Transactions should reach Layer 4 (Gemini AI)");
            System.out.println();
            System.out.println("Descriptions include:");
            System.out.println("  - NACH DR/CR (clearing house debits/credits)");
            System.out.println("  - POS transactions with obscure merchant codes");
            System.out.println("  - SWIFT international transfers");
            System.out.println("  - ECS (Electronic Clearing Service)");
            System.out.println("  - CLG MICR (Clearing/cheque deposits)");
            System.out.println();
            for (Object[] txn : transactions) {
                System.out.printf("  %-50s %8.0f %s%n", txn[2], (Double) txn[3], txn[4]);
            }
        }
    }
}