@echo off
echo ============================================================
echo   PDF TEXT-BASED WORKFLOW
echo   PDFBox (Extract Text) → PDFClown-Style Analysis
echo ============================================================
echo.
echo   This simpler workflow:
echo   1. Uses PDFBox to extract text from encrypted PDF
echo   2. Applies PDFClown-style analysis to the text
echo   3. Shows pattern detection and detailed formatting
echo   4. No temporary files needed
echo.
echo ============================================================

"C:\Program Files\Java\jdk-21\bin\java.exe" ^
-Dfile.encoding=UTF-8 ^
-Dsun.stdout.encoding=UTF-8 ^
-Dsun.stderr.encoding=UTF-8 ^
-classpath "E:\Git Code\Personal Finance NewGit\Personalfinance BE\target\classes;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\pdfbox\2.0.30\pdfbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\org\apache\pdfbox\fontbox\2.0.30\fontbox-2.0.30.jar;C:\Users\Azhar\.m2\repository\commons-logging\commons-logging\1.2\commons-logging-1.2.jar" ^
-Djava.awt.headless=true ^
com.personal.personalfinance.util.PDFWorkflowExtractor ^
"text-mode" ^
"E:\Git Code\Personal Finance NewGit\Documents\reference\Azhar HDFC 6529XXXXXXXXXX74_01-09-2025.PDF" ^
"MOHD1174"

echo.
echo ============================================================
echo   TEXT-BASED WORKFLOW COMPLETE
echo ============================================================
pause