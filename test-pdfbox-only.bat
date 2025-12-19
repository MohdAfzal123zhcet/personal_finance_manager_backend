@echo off
echo ============================================================
echo   Testing PDFBoxPasswordExtractor with ENCRYPTED PDF
echo ============================================================
echo   File: Azhar HDFC bank statement
echo   Password: MOHD1174
echo   Expected: Should successfully extract and display content
echo ============================================================

"C:\Program Files\Java\jdk-21\bin\java.exe" ^
-Dfile.encoding=UTF-8 ^
-classpath "E:\Git Code\Personal Finance NewGit\Personalfinance BE\target\classes;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\pdfbox\2.0.30\pdfbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\fontbox\2.0.30\fontbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\commons-logging\commons-logging\1.2\commons-logging-1.2.jar" ^
com.personal.personalfinance.util.PDFBoxPasswordExtractor ^
"E:\Git Code\Personal Finance NewGit\Documents\reference\Azhar HDFC 6529XXXXXXXXXX74_01-09-2025.PDF" ^
"MOHD1174"

echo.
echo ============================================================
echo   PDFBoxPasswordExtractor Test Complete
echo ============================================================
pause