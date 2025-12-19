@echo off
echo ============================================================
echo   Testing PDFClownPasswordExtractor with UNENCRYPTED PDF
echo ============================================================
echo   File: Sample bank statement (unencrypted)
echo   Library: Genuine PDFClown
echo   Expected: Should extract content with positional analysis
echo ============================================================

"C:\Program Files\Java\jdk-21\bin\java.exe" ^
-Dfile.encoding=UTF-8 ^
-classpath "E:\Git Code\Personal Finance NewGit\Personalfinance BE\target\classes;E:\Git Code\Personal Finance NewGit\Personalfinance BE\lib\pdfclown-0.2.0.jar" ^
com.personal.personalfinance.util.PDFClownPasswordExtractor ^
"E:\Git Code\Personal Finance NewGit\Documents\reference\sample-bank-statement.pdf"

echo.
echo ============================================================
echo   PDFClownPasswordExtractor Test Complete
echo ============================================================
echo   Note: PDFClown shows advanced positional text analysis
echo   and comprehensive document structure information.
echo ============================================================
pause