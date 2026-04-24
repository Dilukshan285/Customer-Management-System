# Customer Management System

A production-grade, full-stack customer management application built with **Spring Boot 2.7** (Java 8) and **React JS** (Vite). It stores data in **MariaDB**, uses **JUnit 5** for testing, **Axios** for HTTP calls, and **Apache Maven** for builds. Supports single-customer CRUD, server-side paginated search, and **asynchronous bulk import/update from Excel files handling up to 1,000,000 rows** without timeouts or memory issues.

---

## Table of Contents

1. [Technology Stack](#technology-stack)
2. [Project Structure](#project-structure)
3. [Features](#features)
4. [Customer Attributes](#customer-attributes)
5. [Database Design](#database-design)
6. [Prerequisites](#prerequisites)
7. [Database Setup](#database-setup)
8. [Running the Backend](#running-the-backend)
9. [Running the Frontend](#running-the-frontend)
10. [Running Tests](#running-tests)
11. [REST API Reference](#rest-api-reference)
12. [Bulk Excel Import](#bulk-excel-import)
13. [Generating the 1,000,000-Row Test File](#generating-the-1000000-row-test-file)
14. [Design Decisions & Performance](#design-decisions--performance)
15. [Troubleshooting](#troubleshooting)

---

## Technology Stack

| Layer | Technology | Version |
|-------|-----------|---------|
| Language | Java | 1.8 (Java 8) |
| Backend Framework | Spring Boot | 2.7.18 |
| Build Tool | Apache Maven | 3.9.9 (bundled in `tools/`) |
| Database | MariaDB | 10.x / 11.x |
| JDBC Driver | MariaDB Java Client | 3.3.3 |
| ORM | Spring Data JPA + Hibernate | (managed by Spring Boot) |
| Validation | JSR 380 (javax.validation) | (managed by Spring Boot) |
| Excel Parsing | Apache POI (poi-ooxml) | 5.2.5 |
| Async Processing | Spring @Async + ThreadPoolTaskExecutor | (managed by Spring Boot) |
| Boilerplate | Lombok | (managed by Spring Boot) |
| Test Framework | JUnit 5 + Mockito + AssertJ | (managed by Spring Boot) |
| Frontend Framework | React | 18.3.1 |
| Frontend Build | Vite | 5.4.12 |
| HTTP Client | Axios | 1.7.9 |
| Maven Exec Plugin | exec-maven-plugin | 3.1.0 |

> All third-party libraries are free, open-source, and use stable release versions.

---

## Project Structure

```
Customer/
├── README.md
├── customers-20.xlsx                  # Small sample Excel for quick testing
├── customers-1m.xlsx                  # 1,000,000-row Excel for stress testing (generated)
│
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/example/customermanagement/
│       │   │   ├── CustomerManagementApplication.java
│       │   │   ├── config/
│       │   │   │   ├── AsyncConfig.java              # @EnableAsync + bulkImportExecutor thread pool
│       │   │   │   └── CorsConfig.java                # CORS for localhost:5173
│       │   │   ├── controller/
│       │   │   │   ├── CustomerController.java        # Paginated CRUD + async bulk upload + job polling
│       │   │   │   ├── MasterDataController.java      # Countries & cities (read-only)
│       │   │   │   └── ApiExceptionHandler.java       # Global @RestControllerAdvice
│       │   │   ├── dto/
│       │   │   │   ├── CustomerRequest.java           # Inbound DTO with javax.validation
│       │   │   │   ├── CustomerResponse.java          # Full detail response (addresses, phones, family)
│       │   │   │   ├── CustomerSummaryResponse.java   # Table-view DTO (id, name, dob, nic)
│       │   │   │   ├── AddressRequest.java            # Address sub-DTO with validation
│       │   │   │   ├── BulkImportResult.java          # Legacy bulk result DTO
│       │   │   │   ├── BulkImportJobStatus.java       # Async job progress response DTO
│       │   │   │   └── MasterDataResponse.java        # id + name for countries/cities
│       │   │   ├── entity/
│       │   │   │   ├── Customer.java                  # → customers table
│       │   │   │   ├── CustomerPhone.java             # → customer_phones table
│       │   │   │   ├── Address.java                   # → addresses table
│       │   │   │   ├── CustomerFamilyLink.java        # → customer_family_links table
│       │   │   │   ├── City.java                      # → cities table (master data)
│       │   │   │   └── Country.java                   # → countries table (master data)
│       │   │   ├── repository/
│       │   │   │   ├── CustomerRepository.java        # @EntityGraph, paginated search queries
│       │   │   │   ├── CustomerPhoneRepository.java
│       │   │   │   ├── AddressRepository.java
│       │   │   │   ├── CustomerFamilyLinkRepository.java
│       │   │   │   ├── CityRepository.java
│       │   │   │   └── CountryRepository.java
│       │   │   ├── service/
│       │   │   │   ├── CustomerService.java           # CRUD + pagination + master data
│       │   │   │   ├── DuplicateCustomerException.java
│       │   │   │   ├── NotFoundException.java
│       │   │   │   └── bulk/
│       │   │   │       ├── CustomerBulkImportService.java  # @Async streaming import
│       │   │   │       ├── BulkImportJob.java              # Thread-safe AtomicInteger tracker
│       │   │   │       └── BulkImportJobTracker.java       # ConcurrentHashMap job registry
│       │   │   └── tools/
│       │   │       └── GenerateTestExcel.java         # 1M-row SXSSFWorkbook generator
│       │   └── resources/
│       │       ├── application.properties
│       │       └── sql/
│       │           ├── ddl.sql                        # Schema (6 tables, FKs, indexes)
│       │           └── dml.sql                        # Master data seed (3 countries, 6 cities)
│       └── test/
│           └── java/com/example/customermanagement/
│               ├── CustomerServiceTest.java           # Mockito unit test
│               └── CustomerBulkImportServiceTest.java # Mockito unit test with temp file
│
├── frontend/
│   ├── index.html
│   ├── package.json
│   ├── vite.config.js                 # Proxy /api → localhost:8080
│   └── src/
│       ├── main.jsx
│       ├── App.jsx                    # Single-page: table, form, detail, bulk upload, polling
│       ├── styles.css                 # Modern CSS with pagination, progress bar, status badges
│       └── api/
│           └── client.js             # Axios instance (baseURL: /api)
│
└── tools/
    └── apache-maven-3.9.9/           # Bundled Maven installation
```

---

## Features

### ✅ Single Customer CRUD
- **Create Customer** – Form with mandatory (name, DOB, NIC) and optional (phones, addresses, family) fields
- **View Customer (Detail)** – Click "Edit" to load full details into the side panel
- **View Customers (Table)** – Server-side paginated table (100 per page) with server-side search by name or NIC
- **Update Customer** – Modify any field and submit
- **Delete Customer** – Confirmation dialog; cascade-deletes phones, addresses, and family links
- **Delete All Customers** – Double-confirmation dialog; efficiently deletes all records using batch operations

### ✅ Async Bulk Import / Update via Excel (up to 1,000,000 rows)
- Upload a `.xlsx` file with customer mandatory fields
- Server saves file to **temp disk**, returns a **job ID immediately** — no HTTP timeout
- Processing runs on a **background thread pool** (`@Async` with `bulkImportExecutor`)
- Frontend **polls every 2 seconds** showing live progress:
  - Color-coded status badge (QUEUED → PROCESSING → COMPLETED/FAILED)
  - Animated indeterminate progress bar
  - Live processed/created/updated/failed counters
  - Expandable error list
- Each batch of **500 rows commits independently** (chunked transactions via `PlatformTransactionManager`)
- **SAX streaming parser** (`XSSFReader` + `XSSFSheetXMLHandler`) — only 1 row in memory
- **File-based `OPCPackage.open(File)`** — ZIP is never buffered in heap
- **JDBC `batchUpdate()`** with `INSERT … ON DUPLICATE KEY UPDATE` — bypasses JPA
- Rows with existing NIC → **updated**; new NIC → **created**
- Failed batches are logged but do **NOT** stop the import

### ✅ Master Data (Cities & Countries)
- Stored in master-data tables (`countries`, `cities`), seeded via DML script
- **No CRUD management on the frontend** — read-only dropdowns for address entry
- Cities cached per country on the frontend to minimize redundant API calls

### ✅ Multiple Addresses
- Each customer can have multiple addresses
- Each address: Address Line 1 (required), Address Line 2 (optional), City (dropdown), Country (dropdown)
- City dropdown dynamically filtered by selected country

### ✅ Multiple Mobile Numbers
- Each customer can have multiple phone numbers (optional)
- Stored in `customer_phones` table

### ✅ Family Members
- A customer can link to other existing customers as family members
- Multi-select dropdown; stored in `customer_family_links` join table

### ✅ Server-Side Pagination & Search
- `GET /api/customers?page=0&size=100&search=John` — returns paginated results
- Handles 1,000,000+ records without browser crashes or connection timeouts
- 400ms debounced search input on frontend

---

## Customer Attributes

| Attribute | Type | Required | Unique | Storage |
|-----------|------|----------|--------|---------|
| Name | `VARCHAR(150)` | ✅ Mandatory | No | `customers.name` |
| Date of Birth | `DATE` | ✅ Mandatory | No | `customers.date_of_birth` |
| NIC Number | `VARCHAR(50)` | ✅ Mandatory | ✅ Yes | `customers.nic_number` (UNIQUE KEY) |
| Mobile Numbers | `VARCHAR(30)` each | ❌ Optional | No | `customer_phones` table (1:N) |
| Family Members | FK → customers | ❌ Optional | Pair unique | `customer_family_links` table (N:N) |
| Addresses | Composite | ❌ Optional | No | `addresses` table (1:N) |

### Address Sub-fields

| Sub-field | Type | Required |
|-----------|------|----------|
| Address Line 1 | `VARCHAR(200)` | ✅ (when address provided) |
| Address Line 2 | `VARCHAR(200)` | ❌ Optional |
| City | FK → `cities.id` | ✅ (when address provided) |
| Country | FK → `countries.id` | ✅ (when address provided) |

---

## Database Design

### Entity-Relationship

```
countries (1) ──── (N) cities
countries (1) ──── (N) addresses
cities    (1) ──── (N) addresses
customers (1) ──── (N) customer_phones
customers (1) ──── (N) addresses
customers (1) ──── (N) customer_family_links (owner side)
customers (1) ──── (N) customer_family_links (family side)
```

### Tables (6 total)

1. **`countries`** – `id` (PK), `name` (UNIQUE)
2. **`cities`** – `id` (PK), `name`, `country_id` (FK → countries)
3. **`customers`** – `id` (PK), `name`, `date_of_birth`, `nic_number` (UNIQUE), `created_at`, `updated_at`
4. **`customer_phones`** – `id` (PK), `customer_id` (FK → customers, CASCADE DELETE), `mobile_number`
5. **`addresses`** – `id` (PK), `customer_id` (FK → customers, CASCADE DELETE), `address_line1`, `address_line2`, `city_id` (FK → cities), `country_id` (FK → countries)
6. **`customer_family_links`** – `id` (PK), `owner_customer_id` (FK → customers, CASCADE DELETE), `family_customer_id` (FK → customers), UNIQUE(`owner_customer_id`, `family_customer_id`)

### Scripts

- **DDL**: `backend/src/main/resources/sql/ddl.sql` — Creates `customer_management` database and all 6 tables with foreign keys, indexes, and cascade delete rules
- **DML**: `backend/src/main/resources/sql/dml.sql` — Seeds 3 countries (Sri Lanka, India, United Kingdom) and 6 cities (Colombo, Kandy, Galle, Chennai, Mumbai, London). Uses `ON DUPLICATE KEY UPDATE` for idempotent re-runs.

---

## Prerequisites

1. **Java 8** (JDK 1.8) – installed and `JAVA_HOME` set
2. **MariaDB** – running on port **3307** (or adjust `application.properties`)
3. **Node.js 16+** with npm
4. **Maven** – system Maven or bundled `tools/apache-maven-3.9.9/bin/mvn`

---

## Database Setup

### Step 1: Create Schema and Tables

```bash
mysql -h localhost -P 3307 -u root -p < backend/src/main/resources/sql/ddl.sql
```

### Step 2: Seed Master Data

```bash
mysql -h localhost -P 3307 -u root -p < backend/src/main/resources/sql/dml.sql
```

### Step 3: Verify Credentials

Edit `backend/src/main/resources/application.properties` if your setup differs:

```properties
spring.datasource.url=jdbc:mariadb://localhost:3307/customer_management?useUnicode=true&characterEncoding=utf8
spring.datasource.username=root
spring.datasource.password=root
spring.datasource.driver-class-name=org.mariadb.jdbc.Driver
```

---

## Running the Backend

```bash
cd backend
mvn spring-boot:run
```

Or with the bundled Maven:

```bash
cd backend
..\tools\apache-maven-3.9.9\bin\mvn spring-boot:run
```

The backend starts on **`http://localhost:8080`**.

### Key Application Properties

| Property | Value | Purpose |
|----------|-------|---------|
| `spring.jpa.hibernate.ddl-auto` | `validate` | Validates entities against DB schema (no auto-create) |
| `spring.jpa.open-in-view` | `false` | Prevents lazy loading outside transactions |
| `hibernate.jdbc.batch_size` | `100` | JDBC batch size for JPA operations |
| `hibernate.order_inserts` | `true` | Groups inserts for batch efficiency |
| `hibernate.order_updates` | `true` | Groups updates for batch efficiency |
| `multipart.max-file-size` | `100MB` | Max upload file size (for bulk Excel) |
| `multipart.max-request-size` | `100MB` | Max HTTP request size |
| `server.port` | `8080` | Backend HTTP port |

---

## Running the Frontend

```bash
cd frontend
npm install
npm run dev
```

The frontend starts on **`http://localhost:5173`** and proxies all `/api/*` requests to `http://localhost:8080` (via `vite.config.js`).

### Frontend Architecture

- **Single-page layout** – Table, form, detail panel, and bulk upload all on one page (`App.jsx`)
- **Server-side pagination** – `GET /api/customers?page=0&size=100&search=` with Prev/Next controls
- **Debounced search** – 400ms delay prevents excessive API calls while typing
- **Async bulk upload** – Submits file → gets job ID → polls every 2s with live progress UI
- **City caching** – Cities per country are cached in React state to avoid redundant API calls
- **Axios client** – Configured in `src/api/client.js` with `baseURL: '/api'`
- **Responsive design** – CSS media queries at 1240px, 900px, and 700px breakpoints

---

## Running Tests

```bash
cd backend
mvn test
```

Or with the bundled Maven:

```bash
cd backend
..\tools\apache-maven-3.9.9\bin\mvn test
```

### Test Classes

| Test Class | What It Tests |
|------------|--------------|
| `CustomerServiceTest` | Verifies `createCustomer()` correctly maps core fields, calls `customerRepository.save()`, and returns expected response. Uses Mockito to mock all 6 repositories. |
| `CustomerBulkImportServiceTest` | Verifies file-based streaming import with chunked transactions. Creates a temp `.xlsx` file with 2 rows, processes it, and asserts `created=2`, `updated=0`, `failed=0`. Mocks `JdbcTemplate` and `PlatformTransactionManager`. |

### Test Tools

- **JUnit 5** – `@Test`, `@ExtendWith(MockitoExtension.class)`, `@TempDir`
- **Mockito** – `@Mock`, `@InjectMocks`, `when()`, `verify()`
- **AssertJ** – `assertThat()`
- **H2** – Available on test classpath for integration tests

---

## REST API Reference

### Customer Endpoints

| Method | Endpoint | Description | Request | Response |
|--------|---------|-------------|---------|----------|
| `GET` | `/api/customers?page=0&size=100&search=` | Paginated list with search | Query params | `Page<CustomerSummaryResponse>` |
| `GET` | `/api/customers/{id}` | Full customer details | – | `CustomerResponse` |
| `POST` | `/api/customers` | Create a new customer | `CustomerRequest` (JSON) | `CustomerResponse` |
| `PUT` | `/api/customers/{id}` | Update a customer | `CustomerRequest` (JSON) | `CustomerResponse` |
| `DELETE` | `/api/customers/{id}` | Delete a customer | – | `204 No Content` |
| `DELETE` | `/api/customers` | Delete all customers | – | `204 No Content` |
| `POST` | `/api/customers/bulk-upload` | Start async bulk import | `multipart/form-data` | `BulkImportJobStatus` |
| `GET` | `/api/customers/bulk-upload/{jobId}` | Poll import progress | – | `BulkImportJobStatus` |

### Master Data Endpoints

| Method | Endpoint | Description | Response |
|--------|---------|-------------|----------|
| `GET` | `/api/master-data/countries` | List all countries | `MasterDataResponse[]` |
| `GET` | `/api/master-data/cities?countryId={id}` | List cities for a country | `MasterDataResponse[]` |

### Async Bulk Import Flow

```
1. POST /api/customers/bulk-upload  (multipart file)
   → Server saves file to temp disk
   → Returns { jobId: "uuid", status: "QUEUED", processed: 0, ... }

2. GET /api/customers/bulk-upload/{jobId}  (frontend polls every 2s)
   → Returns { status: "PROCESSING", processed: 50000, created: 49990, ... }

3. Final poll:
   → Returns { status: "COMPLETED", processed: 1000000, created: 999980, ... }
```

### DTO Schemas

**CustomerRequest** (POST/PUT body):
```json
{
  "name": "John Doe",
  "dateOfBirth": "1990-01-15",
  "nicNumber": "900011111V",
  "mobileNumbers": ["+94771234567", "+94779876543"],
  "addresses": [
    {
      "addressLine1": "123 Main Street",
      "addressLine2": "Apt 4B",
      "cityId": 1,
      "countryId": 1
    }
  ],
  "familyMemberIds": [2, 5]
}
```

**BulkImportJobStatus** (polling response):
```json
{
  "jobId": "a1b2c3d4-...",
  "status": "PROCESSING",
  "processed": 150000,
  "created": 149985,
  "updated": 0,
  "failed": 15,
  "errors": ["Row 42 is missing mandatory fields"],
  "errorMessage": null
}
```

Status values: `QUEUED` → `PROCESSING` → `COMPLETED` or `FAILED`

### Error Responses

```json
{ "status": 409, "message": "NIC number already exists" }
```

| HTTP Status | When |
|-------------|------|
| `400 Bad Request` | Validation fails (blank name, null DOB, missing NIC) |
| `404 Not Found` | Customer, city, country, or family member not found |
| `409 Conflict` | NIC number already exists |
| `500 Internal Server Error` | Unexpected error |

---

## Bulk Excel Import

### File Format

`.xlsx` file (Excel 2007+). First row must contain headers (case-insensitive):

| Column | Header | Required | Format |
|--------|--------|----------|--------|
| A | `name` | ✅ | Text |
| B | `date of birth` or `date_of_birth` | ✅ | `yyyy-MM-dd`, `dd/MM/yyyy`, or `dd-MM-yyyy` |
| C | `nic number` or `nic_number` | ✅ | Text |

### Example

| name | date of birth | nic number |
|------|--------------|------------|
| Nimal Perera | 1990-05-15 | 900511111V |
| Kamal Silva | 25/12/1985 | 851222222V |

### Upsert Logic

- New NIC → customer **created**
- Existing NIC → customer's name and DOB **updated**
- Missing fields or unparseable dates → counted as **failed**, logged in `errors` list

### Performance Architecture (Verified with 1,000,000 Rows)

| Concern | Solution | Detail |
|---------|----------|--------|
| **HTTP timeout** | `@Async` processing | HTTP returns job ID in <1s; processing runs on background thread |
| **Memory (file)** | Temp-file-based loading | Uploaded file → `File.createTempFile()` → `OPCPackage.open(File)` |
| **Memory (rows)** | SAX streaming parser | `XSSFReader` + `XSSFSheetXMLHandler` — 1 row in memory at a time |
| **Transaction size** | Chunked transactions | Each batch of 500 rows commits independently via `PlatformTransactionManager` |
| **DB round trips** | Batch JDBC | 2 SQL calls per 500 rows: 1× SELECT existing NICs + 1× batch UPSERT |
| **JPA overhead** | Bypassed | Raw `JdbcTemplate` for bulk operations |
| **Progress visibility** | Polling endpoint | Frontend polls `GET /bulk-upload/{jobId}` every 2s |
| **Thread pool** | `bulkImportExecutor` | 2 core / 4 max threads |
| **Error resilience** | Non-blocking | Failed batches are logged but do NOT stop the import |
| **Temp cleanup** | Auto-deleted | Temp file deleted after processing completes or fails |

### Verified Results

```
Bulk import completed: created=0, updated=1000000, failed=0
```

---

## Generating the 1,000,000-Row Test File

A generator utility is included that creates a large `.xlsx` file using Apache POI's **SXSSF streaming writer** (only 200 rows in memory).

### Generate

```bash
cd backend
mvn compile exec:java -Dexec.mainClass="com.example.customermanagement.tools.GenerateTestExcel" -Dexec.args="../customers-1m.xlsx 1000000"
```

Or with bundled Maven:

```bash
cd backend
..\tools\apache-maven-3.9.9\bin\mvn compile exec:java -Dexec.mainClass="com.example.customermanagement.tools.GenerateTestExcel" -Dexec.args="../customers-1m.xlsx 1000000"
```

Output: `customers-1m.xlsx` (~18 MB, generated in ~4 seconds).

### Customize Row Count

```bash
# 100,000 rows
mvn compile exec:java -Dexec.mainClass="com.example.customermanagement.tools.GenerateTestExcel" -Dexec.args="../customers-100k.xlsx 100000"

# 10,000 rows (quick test)
mvn compile exec:java -Dexec.mainClass="com.example.customermanagement.tools.GenerateTestExcel" -Dexec.args="../customers-10k.xlsx 10000"
```

### Generated Data Format

| name | date of birth | nic number |
|------|--------------|------------|
| Customer 1 | 1970-01-02 | NIC0000001 |
| Customer 2 | 1970-01-03 | NIC0000002 |
| … | … | … |
| Customer 1000000 | 2019-04-16 | NIC1000000 |

---

## Design Decisions & Performance

### Minimal DB Calls

| Operation | DB Calls | How |
|-----------|----------|-----|
| **List customers (table)** | **1** | Paginated JPQL query returning only core fields; lazy collections untouched |
| **View customer (detail)** | **1** | `@EntityGraph(attributePaths = {"mobileNumbers", "addresses", "addresses.city", "addresses.country", "familyLinks", "familyLinks.familyCustomer"})` loads everything in a single LEFT JOIN |
| **List countries** | **1** | `findAll()` |
| **List cities per country** | **1** | `findByCountryIdOrderByNameAsc()` |
| **Frontend city cache** | **0 extra** | Cities per country cached in React state — same country never fetched twice |
| **Bulk per 500 rows** | **2** | 1× SELECT existing NICs + 1× batch `INSERT … ON DUPLICATE KEY UPDATE` |

### Architecture

- **DTOs separate from entities** – `CustomerRequest`, `CustomerResponse`, `CustomerSummaryResponse` prevent entity leaks
- **`@RestControllerAdvice`** – Centralized exception handling maps domain exceptions to HTTP status codes
- **`javax.validation`** – `@NotBlank`, `@NotNull`, `@PastOrPresent`, `@Valid` on request DTOs
- **CORS** – Configured via `WebMvcConfigurer` for `http://localhost:5173`
- **`ddl-auto=validate`** – Schema managed via SQL scripts, not auto-generated (production-safe)
- **`open-in-view=false`** – No lazy loading outside transactions
- **Cascade deletes** – Both at DB level (`ON DELETE CASCADE`) and application level
- **Server-side pagination** – `Spring Data Page<T>` with paginated JPQL queries
- **Server-side search** – `LIKE` query on name and NIC number

### Async Bulk Import Architecture

```
┌─────────┐     POST /bulk-upload     ┌──────────────────┐
│ Browser │ ──────────────────────▶   │   Controller     │
│         │ ◀── { jobId, QUEUED }     │   save to disk   │
│         │                           │   register job   │
│         │                           │   call @Async    │
│         │     GET /bulk-upload/id   └────────┬─────────┘
│         │ ──────────────────────▶            │
│         │ ◀── { PROCESSING, 50k }           ▼
│         │                           ┌──────────────────┐
│         │     GET /bulk-upload/id   │  Async Thread    │
│         │ ──────────────────────▶   │  OPCPackage(File)│
│         │ ◀── { COMPLETED, 1M }    │  SAX parser      │
└─────────┘                           │  batch 500 rows  │
                                      │  commit each     │
                                      │  delete temp     │
                                      └──────────────────┘
```

---

## Troubleshooting

| Problem | Solution |
|---------|----------|
| `Connection refused` on startup | MariaDB must be on port **3307**; adjust `spring.datasource.url` in `application.properties` |
| `Unknown database 'customer_management'` | Run `ddl.sql` first to create the database |
| `Table doesn't exist` | Run `ddl.sql` before `dml.sql` |
| `Access denied for user 'root'` | Update `spring.datasource.username` / `password` in `application.properties` |
| Frontend shows network errors | Backend must be running on port 8080; Vite proxies `/api` |
| CORS errors in browser | Backend allows `localhost:5173`; update `CorsConfig.java` if needed |
| Bulk upload large file fails | Ensure `max-file-size` and `max-request-size` are ≥ file size (default: 100 MB) |
| `Schema-validation: missing table` | Run `ddl.sql`; `ddl-auto=validate` requires all tables to exist |
| Table crashes with 1M records | Now uses server-side pagination (100 per page); fixed |
| Tests fail to compile | Run `mvn test` from `backend/`; ensure Java 8 on PATH |
| Generator OutOfMemory | Uses SXSSFWorkbook (200-row window); increase `-Xmx` if needed |

---

## License

This project uses only free, open-source, stable-release libraries. No commercial or proprietary dependencies are included.