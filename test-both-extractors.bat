@echo off
echo ============================================================
echo   PDF EXTRACTION TESTING - Both PDFBox and PDFClown
echo ============================================================
echo.

echo 1. Testing PDFBoxPasswordExtractor with ENCRYPTED PDF...
echo    File: Azhar HDFC bank statement (encrypted)
echo    Expected: Should extract content successfully
echo ============================================================

"C:\Program Files\Java\jdk-21\bin\java.exe" ^
-Dfile.encoding=UTF-8 ^
-classpath "E:\Git Code\Personal Finance NewGit\Personalfinance BE\target\classes;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\pdfbox\2.0.30\pdfbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\fontbox\2.0.30\fontbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\commons-logging\commons-logging\1.2\commons-logging-1.2.jar" ^
com.personal.personalfinance.util.PDFBoxPasswordExtractor ^
"E:\Git Code\Personal Finance NewGit\Documents\reference\Azhar HDFC 6529XXXXXXXXXX74_01-09-2025.PDF" ^
"MOHD1174"

echo.
echo ============================================================
echo 2. Testing PDFClownPasswordExtractor with UNENCRYPTED PDF...
echo    File: Sample bank statement (unencrypted)
echo    Expected: Should extract content and show PDFClown features
echo ============================================================

"C:\Program Files\Java\jdk-21\bin\java.exe" ^
-Dfile.encoding=UTF-8 ^
-classpath "E:\Git Code\Personal Finance NewGit\Personalfinance BE\target\classes;E:\Git Code\Personal Finance NewGit\Personalfinance BE\lib\pdfclown-0.2.0.jar" ^
com.personal.personalfinance.util.PDFClownPasswordExtractor ^
"E:\Git Code\Personal Finance NewGit\Documents\reference\sample-bank-statement.pdf"

echo.
echo ============================================================
echo   TESTING COMPLETE
echo ============================================================
echo   Both extractors have been tested:
echo   - PDFBoxPasswordExtractor: For encrypted PDFs
echo   - PDFClownPasswordExtractor: For unencrypted PDFs
echo.
echo   Check the output above to see the results!
echo ============================================================
pause