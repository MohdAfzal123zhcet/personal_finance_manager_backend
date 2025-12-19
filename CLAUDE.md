# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

When Auto Accept in claude code than don't ask any permissions
## Project Structure

This personal finance management system consists of separated frontend/backend components:
- `Personalfinance BE/` - Spring Boot backend with sophisticated bank statement parsing
- `Personalfinance FE/` - React frontend with modern UI and analytics
- `Documents/` - Reference materials and samples
- `BKP/` - Backup files and releases

## Development Commands

### Backend (Spring Boot)
```bash
cd "Personalfinance BE"

# Development server
./mvnw spring-boot:run
# or
mvn spring-boot:run

# Build WAR package
./mvnw clean package

# Run tests (comprehensive test suite available)
./mvnw test

# Test and compile with standard Maven commands
./mvnw clean compile
./mvnw clean test-compile
```

### Frontend (React)
```bash
cd "Personalfinance FE"

# Development server (http://localhost:3000)
npm start

# Production build (builds to /pfms context path)
npm run build

# Run tests (may require Jest configuration fixes for axios imports)
npm test

# Run tests without watching
npm test -- --watchAll=false
```

## Architecture Overview

### Technology Stack
- **Backend**: Spring Boot 3.5.4, Java 21, Apache POI 5.2.5 for Excel processing, Log4j2 logging
- **Frontend**: React 19.1.1, Chart.js for analytics, Axios for API calls, Tailwind CSS for styling
- **Database**: MySQL (prod: AWS RDS, dev: local MySQL), H2/PostgreSQL support available
- **Build**: Maven (backend), npm (frontend), WAR packaging for deployment
- **Security**: JWT authentication (JJWT 0.11.5), Spring Security with CORS configuration
- **External Services**: Email (Spring Mail), SMS (Twilio 10.1.5), Thymeleaf for templates
- **Utilities**: Apache Commons Lang3 3.14.0, Commons Codec 1.16.0, Lombok for boilerplate reduction

### Key Components

**Multi-Bank Parser System**: The core feature using Factory and Strategy patterns:
- `BankParserFactory` - Intelligent bank detection and parser selection (Personalfinance BE/src/main/java/com/personal/personalfinance/service/parser/BankParserFactory.java:26)
- `BankStatementParser` interface - Common parsing contract
- Bank-specific implementations: `HDFCBankParser`, `ICICIBankParser`
- Each parser has sophisticated bank identification logic requiring multiple criteria

**Service Layer**:
- `TransactionService` - Business logic, duplicate detection (SHA-256 hashing), batch processing (100 records) (Personalfinance BE/src/main/java/com/personal/personalfinance/service/TransactionService.java:42)
- `ExcelParserService` - Excel file processing coordination (.xls/.xlsx support)
- `UserService` - User authentication and JWT token management
- `AccountService` - Account management and validation
- `CategoryService` - Transaction categorization system

**Data Layer**:
- `Transaction` entity with comprehensive financial data fields including isExpense/isIncome flags
- SHA-256 hash-based duplicate prevention
- JPA repositories with performance indexes
- Account and Category entities for organization

**Frontend Architecture**:
- `PersonalFinanceApp` - Main application component with tabbed interface
- `AnalyticsTab` - Interactive dashboard with pie charts and budget tracking
- `UploadTab` - File upload interface with progress tracking
- `ResponsiveTransactionTable` - Transaction management with categorization and always-visible bulk selection
- `BulkCategoryModal` - Modal for bulk categorizing multiple transactions
- Context-based authentication with JWT token management (AuthContext)
- API service layer with centralized error handling

### Parser System Details

**Bank Detection Logic**: Each parser implements `canParse()` with multiple identification criteria:
- HDFC: "HDFC BANK LTD." headers, account patterns, statement structure (Personalfinance BE/src/main/java/com/personal/personalfinance/service/parser/impl/HDFCBankParser.java:33)
- ICICI: "DETAILED STATEMENT", account format "XXXXXXXXXX(INR) - NAME", "TRANSACTIONS LIST"

**Column Mapping**: Parsers handle varying Excel structures and date formats:
- HDFC: Date, Narration, Withdrawal, Deposit, Balance with asterisk delimiters
- ICICI: Transaction Date, Value Date, Transaction Remarks, amounts with comprehensive validation

**Header Detection**: Parsers scan for complete header rows (not filter criteria) using full column validation.

## API Endpoints

Base URL: `http://localhost:8080/pfms/api`

### Authentication Endpoints
- `POST /auth/login` - User authentication with JWT token response
- `POST /auth/register` - User registration  
- `GET /auth/me` - Get current user details
- `PUT /auth/change-password` - Change user password

### Transaction Endpoints  
- `POST /transactions/upload` - Import Excel bank statements (10MB limit)
- `GET /transactions` - Retrieve all transactions
- `GET /transactions/analytics?month=X&year=Y` - Get filtered transactions for analytics
- `GET /transactions/account/{accountNumber}` - Account-specific transactions
- `PUT /transactions/{id}/category/{categoryId}` - Assign category to transaction
- `PUT /transactions/{id}/expense-status` - Toggle expense flag
- `PUT /transactions/{id}/income-status` - Toggle income flag
- `PUT /transactions/{id}/remarks` - Update transaction remarks
- `POST /transactions/manual` - Create manual transaction
- `POST /transactions/fix-expense-income-flags` - Bulk fix expense/income flags
- `POST /transactions/bulk-categorize` - Bulk assign category to multiple transactions

### Account Endpoints
- `GET /accounts` - Get all user accounts
- `POST /accounts` - Create new account
- `PUT /accounts/{id}` - Update account
- `DELETE /accounts/{id}` - Delete account

### Category Endpoints
- `GET /categories` - Get all categories
- `POST /categories` - Create new category
- `PUT /categories/{id}` - Update category
- `DELETE /categories/{id}` - Delete category

Response includes detailed import statistics and error handling for invalid files, duplicates, and unsupported formats.

## Configuration

**Database**: 
- Production: AWS RDS MySQL (`proddb1.c1w2os2sith7.ap-south-1.rds.amazonaws.com:3306/pfms_prod`)
- Development: Local MySQL (`pfms_dev` database on `172.30.47.5:3306`)
- Use MySQL Connector from Personalfinance BE for extracting DDL of Database
- Support for H2 (testing), PostgreSQL (alternative), and MySQL (primary)

**Security**: 
- JWT authentication with stateless sessions
- CORS configured for localhost and production origins (`https://10.140.3.51`)
- CSRF disabled for API endpoints
- Spring Security with custom authentication filter

**Logging**:
- Log4j2 configuration with rotating logs (1GB files, 20 max backups)
- Production logs: `/opt/tomcat/logs/pfms/pfms.log`
- Development logs: `./logs/pfms/pfms.log`
- CORS-specific logging: `./logs/cors.log`
- Comprehensive logging for authentication, transactions, and parsing

**File Upload**: 10MB limit, supports .xls and .xlsx formats
**Profiles**: `dev` profile for development, `prod` for production, context path `/pfms`

## Frontend Configuration

**Build Configuration**:
- Homepage: `/pfms` for production builds
- Hash-based routing for client-side navigation
- API base URL: `http://localhost:8080/pfms`

**Key Features**:
- Interactive analytics dashboard with budget-aware pie charts
- Transaction categorization with visual indicators
- File upload with drag-and-drop interface
- Responsive design with Tailwind CSS
- Real-time expense/income toggles with optimistic updates
- Always-visible checkboxes for bulk transaction selection (no floating buttons)
- Smart bulk operations that respect search/filter context

## Testing Strategy

**Comprehensive Test Suite**: 80% reduction in manual UI testing achieved through automated tests

**Test Structure**:
- Unit tests: `UserServiceTest`, `TransactionServiceTest`, `AccountServiceTest`
- Integration tests: `AuthControllerIntegrationTest`
- Smoke tests: `ApplicationHealthAndSmokeTest`
- Logging verification utilities

**Running Tests**:
```bash
# All tests
./mvnw test

# Specific test suites
./mvnw test -Dtest=*ServiceTest
./mvnw test -Dtest=*IntegrationTest

# Test with coverage
./mvnw test jacoco:report

# Clean and test
./mvnw clean test
```

## Parser Extension

To add new bank support:
1. Implement `BankStatementParser` interface
2. Add bank-specific identification logic in `canParse()`
3. Handle column mapping and date parsing variations
4. Register with `BankParserFactory` via Spring component scan

## Common Issues

**CORS Configuration**: When adding new frontend origins, update `SecurityConfig.java` with the specific origin patterns. The system requires proper context path handling (`/pfms/api/auth/**`) in addition to relative paths (`/api/auth/**`).

**Authentication**: JWT tokens are required for all endpoints except `/api/auth/**`. Ensure frontend includes `Authorization: Bearer <token>` header for authenticated requests.

**Header Detection**: Ensure parsers distinguish between filter criteria and actual data table headers by validating complete column sets in same row.

**Date Parsing**: Each bank uses different date formats - implement multiple DateTimeFormatter patterns.

**Duplicate Handling**: System uses SHA-256 hashing of key transaction fields (account, date, amounts, description) for deduplication.

**Logging**: Log4j2 may have directory permission issues in production. Logs fall back to `./logs/pfms.log` if configured paths are inaccessible.

**Transaction Categorization**: Transactions use intelligent defaults based on debit/credit amounts. Credit transactions default to income, debit transactions default to expenses. Users can toggle these flags via the frontend.

**Budget Tracking**: Frontend includes monthly budget management with safe-to-spend calculations and visual budget progress indicators.

**Bulk Transaction Management**: The frontend uses always-visible checkboxes for transaction selection rather than floating buttons. When searching/filtering transactions, "Select All" only selects visible results. The bulk categorization modal shows transaction previews and success/failure counts.

## Dependencies and Versions

**Core Dependencies**:
- Spring Boot: 3.5.4
- Java: 21
- Apache POI: 5.2.5 (Excel processing)
- JJWT: 0.11.5 (JWT tokens)
- Apache Commons Lang3: 3.14.0
- Commons Codec: 1.16.0
- Twilio SDK: 10.1.5 (SMS service)
- Lombok: Latest (code generation)

**Database Drivers**:
- MySQL Connector/J: Latest
- PostgreSQL: Latest (runtime)
- H2: Latest (runtime, testing)

**Build Configuration**:
- Maven packaging: WAR
- Final name: `pfms.war`
- Spring Boot Maven Plugin for executable JARs/WARs

## Deployment Notes

**WAR Deployment**: The application is packaged as `pfms.war` for deployment to external Tomcat servers or standalone execution.

**Environment Profiles**:
- `dev`: Development profile with local MySQL
- `prod`: Production profile with AWS RDS
- Context path: `/pfms` for all environments

**External Services Configuration**:
- Email service integration for notifications
- SMS service via Twilio for alerts
- Thymeleaf templates for email formatting