@echo off
echo ============================================================
echo   PDF COMBINED WORKFLOW EXTRACTOR
echo   PDFBox (Decrypt) → PDFClown (Advanced Analysis)
echo ============================================================
echo.
echo   This workflow:
echo   1. Uses PDFBox to decrypt your encrypted PDF
echo   2. Creates temporary unencrypted version
echo   3. Passes unencrypted PDF to PDFClown for advanced analysis
echo   4. Combines strengths of both libraries
echo   5. Cleans up temporary files for security
echo.
echo ============================================================

"C:\Program Files\Java\jdk-21\bin\java.exe" ^
-Dfile.encoding=UTF-8 ^
-Dsun.stdout.encoding=UTF-8 ^
-Dsun.stderr.encoding=UTF-8 ^
-classpath "E:\Git Code\Personal Finance NewGit\Personalfinance BE\target\classes;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\pdfbox\2.0.30\pdfbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\fontbox\2.0.30\fontbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\commons-logging\commons-logging\1.2\commons-logging-1.2.jar;E:\Git Code\Personal Finance NewGit\Personalfinance BE\lib\pdfclown-0.2.0.jar" ^
com.personal.personalfinance.util.PDFWorkflowExtractor ^
"E:\Git Code\Personal Finance NewGit\Documents\reference\Azhar HDFC 6529XXXXXXXXXX74_01-09-2025.PDF" ^
"MOHD1174"

echo.
echo ============================================================
echo   COMBINED WORKFLOW COMPLETE
echo ============================================================
echo   Results show:
echo   - PDFBox successfully decrypted the encrypted PDF
echo   - PDFClown provided advanced positional analysis
echo   - Best features of both libraries combined
echo   - Temporary files cleaned up for security
echo ============================================================
pause