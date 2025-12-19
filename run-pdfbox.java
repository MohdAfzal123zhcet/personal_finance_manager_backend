// Simple test runner for PDFBoxPasswordExtractor
import com.personal.personalfinance.util.PDFBoxPasswordExtractor;

public class RunPDFBox {
    public static void main(String[] args) {
        System.out.println("🚀 Running PDFBoxPasswordExtractor Test...");
        
        // Test with your encrypted HDFC bank statement
        String encryptedPDF = "E:\\Git Code\\Personal Finance NewGit\\Documents\\reference\\Azhar HDFC 6529XXXXXXXXXX74_01-09-2025.PDF";
        String password = "MOHD1174";
        
        System.out.println("📄 Testing encrypted PDF: " + encryptedPDF);
        System.out.println("🔑 Using password: " + password);
        
        PDFBoxPasswordExtractor.extractAndPrint(encryptedPDF, password);
        
        System.out.println("✅ PDFBoxPasswordExtractor test completed!");
    }
}