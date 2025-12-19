package com.personal.personalfinance.service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PDFParserTest {

    @Autowired
    private PDFParserService pdfParserService;

    @Test
    void testHDFCCreditCardLineSplitting() throws Exception {
        // Use reflection to access the private method for testing
        java.lang.reflect.Method method = PDFParserService.class.getDeclaredMethod("splitPDFLine", String.class);
        method.setAccessible(true);

        // Test 1: The exact format that was causing issues (simple amount)
        String testLine1 = "02/08/2025 18:43:51 UPI-Zepto 208.00";
        String[] result1 = (String[]) method.invoke(pdfParserService, testLine1);
        
        assertEquals(4, result1.length, "Should return 4 columns for HDFC credit card format");
        assertEquals("02/08/2025 18:43:51", result1[0], "First column should be combined datetime");
        assertEquals("UPI-Zepto", result1[1], "Second column should be description");
        assertEquals("208.00", result1[2], "Third column should be amount");
        
        System.out.println("✅ Test 1 - Simple amount HDFC PDF parsing fix verified:");
        System.out.println("   Input: " + testLine1);
        System.out.println("   Output columns: " + result1.length);
        for (int i = 0; i < result1.length; i++) {
            System.out.println("   Column " + (i + 1) + ": " + result1[i]);
        }

        // Test 2: Amount with comma separator (your improved regex)
        String testLine2 = "02/08/2025 18:43:51 UPI-BigPayment 1,234.56";
        String[] result2 = (String[]) method.invoke(pdfParserService, testLine2);
        
        assertEquals(4, result2.length, "Should return 4 columns for comma-separated amount");
        assertEquals("02/08/2025 18:43:51", result2[0], "First column should be combined datetime");
        assertEquals("UPI-BigPayment", result2[1], "Second column should be description");
        assertEquals("1,234.56", result2[2], "Third column should be comma-separated amount");
        
        System.out.println("✅ Test 2 - Comma-separated amount HDFC PDF parsing verified:");
        System.out.println("   Input: " + testLine2);
        System.out.println("   Output columns: " + result2.length);
        for (int i = 0; i < result2.length; i++) {
            System.out.println("   Column " + (i + 1) + ": " + result2[i]);
        }

        // Test 3: Large amount with multiple commas
        String testLine3 = "02/08/2025 18:43:51 UPI-VeryBigPayment 12,345,678.90";
        String[] result3 = (String[]) method.invoke(pdfParserService, testLine3);
        
        assertEquals(4, result3.length, "Should return 4 columns for large comma-separated amount");
        assertEquals("02/08/2025 18:43:51", result3[0], "First column should be combined datetime");
        assertEquals("UPI-VeryBigPayment", result3[1], "Second column should be description");
        assertEquals("12,345,678.90", result3[2], "Third column should be large comma-separated amount");
        
        System.out.println("✅ Test 3 - Large comma-separated amount HDFC PDF parsing verified:");
        System.out.println("   Input: " + testLine3);
        System.out.println("   Output columns: " + result3.length);
        for (int i = 0; i < result3.length; i++) {
            System.out.println("   Column " + (i + 1) + ": " + result3[i]);
        }
    }
}