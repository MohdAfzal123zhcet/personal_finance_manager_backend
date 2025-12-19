# PDFClown Setup Instructions

This directory contains the PDFClown JAR file required for the `PDFClownPasswordExtractor` to function.

## Required Files

Place the following file in this directory:
- `pdfclown-0.2.0.jar` - The genuine PDFClown library

## Download Instructions

### Option 1: Download from SourceForge
1. Visit: https://sourceforge.net/projects/clown/
2. Download the latest PDFClown distribution
3. Extract the ZIP file
4. Locate the JAR file in: `PDFClown/java/pdfclown.lib/build/package/pdfclown.jar`
5. Copy it to this directory and rename to: `pdfclown-0.2.0.jar`

### Option 2: Install to Local Maven Repository
If you prefer to use the local Maven repository instead of system path:

```bash
mvn install:install-file \
  -Dfile=pdfclown.jar \
  -DgroupId=org.pdfclown \
  -DartifactId=pdfclown \
  -Dversion=0.2.0 \
  -Dpackaging=jar
```

Then update `pom.xml` to remove the `<scope>system</scope>` and `<systemPath>` elements.

## Verification

After placing the JAR file, verify the setup:

1. Check that `lib/pdfclown-0.2.0.jar` exists
2. Run: `mvn clean compile`
3. The compilation should succeed without PDFClown dependency errors

## Usage

Once set up, the `PDFClownPasswordExtractor` class will:
- Load PDF files using genuine PDFClown library
- Extract text with positional information
- Handle password-protected PDFs
- Provide comprehensive console logging
- Support detailed document analysis

## Example Usage

```java
// Extract from password-protected PDF
PDFClownPasswordExtractor.extractAndPrint("document.pdf", "password123");

// Extract from unprotected PDF
PDFClownPasswordExtractor.extractAndPrint("document.pdf", null);
```

## Features

The genuine PDFClown implementation provides:

- ❌ **Password-protected PDF support** - NOT SUPPORTED in v0.2.0
- ✅ Positional text extraction with coordinates (unencrypted PDFs only)
- ✅ Comprehensive document metadata analysis
- ✅ Page-by-page text processing with line numbers
- ✅ Content pattern detection (dates, amounts, accounts)
- ✅ Document structure analysis
- ✅ Form field detection
- ✅ Detailed console logging with progress indicators

## ⚠️ IMPORTANT LIMITATION

**PDFClown version 0.2.0 does NOT support encrypted/password-protected PDF files.**

Error message: `"Encrypted files are currently not supported."`

### For Encrypted PDFs:
- Use `PDFBoxPasswordExtractor` instead
- Wait for future PDFClown releases with encryption support
- Decrypt PDFs using external tools first

## Troubleshooting

### ClassNotFoundException
- Ensure `pdfclown-0.2.0.jar` is present in the `lib/` directory
- Check file permissions
- Verify the JAR file is not corrupted

### Password Errors
- PDFClown handles passwords during file construction
- Ensure the correct password is provided
- Some PDFs may have different user/owner passwords

### Compilation Issues
- Run `mvn clean compile` to check for dependency issues
- Ensure Java 21 compatibility
- Check that all PDFClown dependencies are resolved

## License

PDFClown is covered by the GNU LGPL v3. Ensure compliance with license terms in your project.