// Simple test runner for PDFClownPasswordExtractor
import com.personal.personalfinance.util.PDFClownPasswordExtractor;

public class RunPDFClown {
    public static void main(String[] args) {
        System.out.println("🧠 Running PDFClownPasswordExtractor Test...");
        
        // Test with unencrypted sample bank statement
        String unencryptedPDF = "E:\\Git Code\\Personal Finance NewGit\\Documents\\reference\\sample-bank-statement.pdf";
        
        System.out.println("📄 Testing unencrypted PDF: " + unencryptedPDF);
        System.out.println("🔓 No password required for this test");
        
        PDFClownPasswordExtractor.extractAndPrint(unencryptedPDF, null);
        
        System.out.println("✅ PDFClownPasswordExtractor test completed!");
    }
}