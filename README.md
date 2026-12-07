# 🌟 Fundraising Platform

[![Java 25](https://img.shields.io/badge/Java-25-orange.svg?style=flat-square&logo=openjdk)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1-brightgreen.svg?style=flat-square&logo=springboot)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg?style=flat-square&logo=postgresql)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED.svg?style=flat-square&logo=docker)](https://www.docker.com/)
[![OpenAPI / Swagger](https://img.shields.io/badge/OpenAPI-3.0-85EA2D.svg?style=flat-square&logo=swagger)](https://swagger.io/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square)](https://opensource.org/licenses/MIT)

A modern, high-performance platform powering charitable fundraising and crowdfunding campaigns. Engineered with **Spring Boot**, **Spring Data JPA**, **Hibernate**, and **PostgreSQL**, adhering to Clean Architecture, Domain-Driven Design (DDD), and strict RESTful design principles.

---

## 📑 Table of Contents

- [Architectural Overview](#-architectural-overview)
- [Web Frontend (Built-in SPA)](#-web-frontend-built-in-spa)
- [Authentication & Authorization](#-authentication--authorization)
- [Data Model & Database Schema](#-data-model--database-schema)
- [Real-Time Analytics & Aggregation](#-real-time-analytics--aggregation)
- [Core Business Workflows](#-core-business-workflows)
- [REST API Specification](#-rest-api-specification)
- [Automated Testing Strategy](#-automated-testing-strategy)
- [Quick Start & Local Deployment](#-quick-start--local-deployment)
- [Architecture & Feature Highlights](#-architecture--feature-highlights)

---

## 🏛️ Architectural Overview

The application is structured following a **Three-Tier Layered Architecture** with strict layer encapsulation:

```
         [ Web / Mobile Clients / Adminer ]
                         │
                         ▼  (JSON / HTTP)
 ┌─────────────────────────────────────────────────────────┐
 │               Presentation Layer (REST & SPA)           │
 │  - AuthController, CustomerController,                  │
 │    FundraisingController, DonationController,           │
 │    SpaForwardController                                 │
 │  - OpenAPI 3.0 / Swagger Annotations & Location Headers │
 └─────────────────────────┬───────────────────────────────┘
                           │  (DTO Records: Request / Response)
                           ▼
 ┌─────────────────────────────────────────────────────────┐
 │             Application Logic Layer (Services)          │
 │  - AuthService, CustomerService, FundraisingService,    │
 │    DonationService, FavouriteService                    │
 │  - Transaction boundaries, Domain Validations,          │
 │    Cross-Service Orchestration, Clean Entity Mappers    │
 └─────────────────────────┬───────────────────────────────┘
                           │  (Domain JPA Entities)
                           ▼
 ┌─────────────────────────────────────────────────────────┐
 │               Persistence Layer (Data)                  │
 │  - CustomerRepository, FundraisingRepository,           │
 │    DonationRepository                                   │
 │  - Spring Data JPA, Hibernate ORM, Custom JPQL Queries  │
 └─────────────────────────┬───────────────────────────────┘
                           │  (SQL / JDBC)
                           ▼
                 [ PostgreSQL DB Server ]
```

### Key Engineering Patterns
- **Layered Architecture & Separation of Concerns**: Controllers communicate strictly via Service interfaces, preventing HTTP layer logic from leaking into domain logic.
- **Domain Service Collaboration**: Services encapsulate domain rules and coordinate cross-entity workflows (e.g., verifying donor accounts and campaign validity before processing a donation) while delegating database access to their respective Repositories.
- **DTO Isolation**: Database entities are completely segregated from API consumers using immutable Java `record` classes (`*RequestDto` and `*ResponseDto`).
- **Standardized Error Handling**: Centralized exception handler (`GlobalExceptionHandler`) emitting **RFC 7807 Problem Details** for unified, client-friendly error reporting.
- **RESTful Compliance**: HTTP POST endpoints return `201 Created` with a fully qualified `Location` header pointing to newly minted resources.

---

## 🎨 Web Frontend (Built-in SPA)

The application ships with a built-in, minimalist Single-Page Application served directly by Spring Boot at **`http://localhost:8080/`** — zero external build pipeline and zero CORS overhead (same-origin with `/api/**`).

- **Zero-Dependency Stack**: Built with semantic Vanilla HTML, modern CSS custom properties, and native ES Modules under `app/src/main/resources/static/`.
- **Light & Dark Theme**: Instant theme toggle with persisted user preference and clean, accessible typography.
- **History API SPA Routing**: Deep-linkable client routes (`/campaigns`, `/campaigns/{id}`, `/donations`, `/favourites`, `/profile`, `/admin`, `/login`, `/register`) forwarded transparently to `/index.html` by `SpaForwardController` (annotated with `@Hidden` so OpenAPI specs remain strictly REST-only).
- **Full User & Admin Capabilities**: Browse campaigns and live top-donor leaderboards, register/log in with stateless JWT, create/edit campaigns, submit donations, manage favourites and profile settings, plus a dedicated Admin console for customer directory, search, and role management.

---

## 🔐 Authentication & Authorization

The platform uses **Stateless JWT (HS256)** authentication via Spring Security with **BCrypt** password hashing (automatically generating a cryptographically random salt per password).

### Auth Flow
- **Register (`POST /api/auth/register`)**: Creates a `USER` account using `username`, `email`, and `password` (optional profile fields) and immediately returns a Bearer JWT.
- **Login (`POST /api/auth/login`)**: Accepts either `username` or `email` (`login`) plus `password` and returns a Bearer JWT.
- **Current Profile (`GET /api/auth/me`)**: Returns the authenticated user's profile.
- **Default Admin Seeding**: On startup, `AdminInitializer` creates a default `ADMIN` account (`admin` / `admin@example.com` / `admin123`, configurable via `APP_ADMIN_*` environment variables) if no `ADMIN` exists in the database.

### Role-Based Access Control (RBAC)
| Role | Allowed Operations |
|---|---|
| **Anonymous** | Access the built-in Web Frontend (`/`, static assets, and SPA routes), read all fundraisings (`GET /api/fundraisings/**` except `/favoured`), read donations (`GET /api/donations/**`), register & log in (`/api/auth/register`, `/api/auth/login`), Swagger/OpenAPI. |
| **USER (`ROLE_USER`)** | All public endpoints + `GET /api/auth/me` + view/update/delete **own** account (cannot change role) + view/modify **own** favourites + create/update/delete **own** fundraisings & donations (`creatorId`/`customerId` auto-populated from JWT if omitted). |
| **ADMIN (`ROLE_ADMIN`)** | Unrestricted access to all endpoints, including `GET /api/customers`, `GET /api/customers/search`, `POST /api/customers`, `GET /api/fundraisings/{id}/favoured`, role management, and managing any user's resources. |

---

## 🗄️ Data Model & Database Schema

The domain model consists of **3 domain entities** with **UUID** primary keys and **1 Many-to-Many association**, yielding exactly **4 relational database tables**:

1. `customer` — user profiles for campaign creators and donors.
2. `fundraising` — charitable fundraising campaigns with target goals and descriptions.
3. `donation` — financial contributions linked to donor customers and targeted campaigns.
4. `favourite_customer_fundraising` — join table managing customer-favourited campaigns (M:N).

### Entity Relationship Diagram (ERD)

```mermaid
erDiagram
    CUSTOMER ||--o{ FUNDRAISING : "creates"
    CUSTOMER ||--o{ DONATION : "donates"
    FUNDRAISING ||--o{ DONATION : "receives"
    CUSTOMER }o--o{ FUNDRAISING : "favourites (M:N)"

    CUSTOMER {
        UUID id PK
        string username UK
        string email UK
        string passwordHash
        string role
        string firstName
        string lastName
        string phoneNumber
    }

    FUNDRAISING {
        UUID id PK
        string name
        numeric goal
        string description
        UUID creator_id FK
    }

    DONATION {
        UUID id PK
        numeric amount
        timestamp donationDate
        string description
        UUID customer_id FK
        UUID fundraising_id FK
    }

    FAVOURITE_CUSTOMER_FUNDRAISING {
        UUID customer_id PK,FK
        UUID fundraising_id PK,FK
    }
```

---

## ⚡ Real-Time Analytics & Aggregation

To provide real-time campaign leaderboard analytics, the platform utilizes database-level aggregation via **JPQL**:

### Business Goal
**"Retrieve the Top-N most generous donors for a given fundraising campaign, ordered by their total accumulated donation amount."**

### Implementation Details
- **Location**: [`DonationRepository.java`](app/src/main/java/io/github/listerstellar/fundraising/repository/DonationRepository.java)
- **Endpoint**: `GET /api/fundraisings/{id}/top-donors?limit=5`
- **JPQL Query**:
```java
@Query("""
    SELECT new io.github.listerstellar.fundraising.dto.TopDonorDto(
        d.customer.id,
        d.customer.username,
        d.customer.firstName,
        d.customer.lastName,
        SUM(d.amount)
    )
    FROM Donation d
    WHERE d.fundraising.id = :fundraisingId
    GROUP BY d.customer.id, d.customer.username, d.customer.firstName, d.customer.lastName
    ORDER BY SUM(d.amount) DESC
""")
List<TopDonorDto> findTopDonorsByFundraisingId(@Param("fundraisingId") UUID fundraisingId, Pageable pageable);
```

### Highlights:
- ✅ **Database-Level Execution**: Aggregations are evaluated directly inside the database engine, avoiding in-memory stream filtering.
- ✅ **Multi-entity JOIN**: Joins `Donation` with `Customer` and `Fundraising`.
- ✅ **Aggregation (`SUM`)**: Computes total contributions across multiple donations made by the same user.
- ✅ **Grouping (`GROUP BY`)**: Groups by individual customer identity.
- ✅ **Parameterized & Ordered**: Accepts campaign ID parameter and orders by calculated sum descending (`ORDER BY SUM(d.amount) DESC`).
- ✅ **Type-Safe DTO Projection**: Directly instantiates `TopDonorDto` within the JPQL projection.

---

## 🔄 Core Business Workflows

The built-in Web SPA implements a single-click **Smart Donate & Loyalty Workflow** (in [`donations.js`](app/src/main/resources/static/js/views/donations.js)) that orchestrates multiple REST endpoints and client-side business rules when a user clicks **Donate**:

```mermaid
sequenceDiagram
    autonumber
    actor User as Donor (Web SPA)
    participant API as Backend REST API
    participant DB as PostgreSQL

    User->>API: 1a. GET /api/fundraisings/{id} (Verify campaign & goal)
    User->>API: 1b. GET /api/donations?fundraisingId={id} (Live progress)
    API->>DB: Query campaign & existing donations
    DB-->>API: Campaign goal & donations
    API-->>User: Live raisedBefore & goal

    opt If raisedBefore >= goal
        User->>User: Prompt confirmation to contribute above goal
    end

    User->>API: 2. POST /api/donations (Submit Donation)
    API->>DB: Insert into donation table
    DB-->>API: Donation saved
    API-->>User: 201 Created (Location: /api/donations/{donationId})

    opt If single amount >= 100 EUR or cumulative donor total >= 100 EUR
        opt If admin donating on another user's behalf
            User->>API: 3a. GET /api/customers/{id}/favourites (Check existing)
            API-->>User: Current favourites
        end
        opt If not yet favourited
            User->>API: 3b. POST /api/customers/{id}/favourites/{fundraisingId}
            API->>DB: Insert into favourite_customer_fundraising
            API-->>User: 204 No Content (Auto-added to favourites)
        end
    end

    User->>API: 4. GET /api/fundraisings/{id}/top-donors?limit=5 (Check Leaderboard)
    API->>DB: Execute JPQL aggregation
    DB-->>API: Ranked top donors
    API-->>User: 200 OK (Highlight Top-5 rank & goal milestone)
```

1. **Step 1: Live Campaign & Progress Pre-Check** — Fetches live campaign details (`GET /api/fundraisings/{id}`) and existing contributions (`GET /api/donations?fundraisingId={id}`) in parallel to verify the campaign exists, calculate live `raisedBefore` vs. `goal`, ask for confirmation if the campaign is already funded, and detect whether this donation crosses the 100% goal milestone.
2. **Step 2: Contribution Creation** — Submits `POST /api/donations` to persist the donation.
3. **Step 3: Loyalty Auto-Favourite Rule** — If the single contribution or the donor's cumulative total for that campaign reaches **€100+**, checks whether the campaign is already in the donor's favourites (from local state for self, or `GET /api/customers/{id}/favourites` when an admin donates on another user's behalf) and automatically links it via `POST /api/customers/{id}/favourites/{fundraisingId}`. Wrapped safely so an optional favourite error never masks a completed donation.
4. **Step 4: Live Leaderboard Check & Summary Feedback** — Queries `GET /api/fundraisings/{id}/top-donors?limit=5` to see whether the donor entered the Top 5 and presents a unified summary toast (amount donated, goal reached milestone, auto-favourited status, and Top-5 rank).

---

## 📡 REST API Specification

Interactive Swagger UI documentation is available at:
👉 **`http://localhost:8080/swagger-ui.html`**  
Machine-readable OpenAPI JSON spec:  
👉 **`http://localhost:8080/api-docs`**

### Summary of Endpoints

| Resource | Method | Path | Access | Description | Success Status |
|---|---|---|---|---|---|
| **Auth** | `POST` | `/api/auth/register` | Public | Register `USER` account and issue JWT | `201 Created` |
| | `POST` | `/api/auth/login` | Public | Log in via username or email + password | `200 OK` |
| | `GET` | `/api/auth/me` | Authenticated | Get currently authenticated user profile | `200 OK` |
| **Customers** | `GET` | `/api/customers` | `ADMIN` | List all registered customers | `200 OK` |
| | `GET` | `/api/customers/{id}` | Owner / `ADMIN` | Get customer by UUID | `200 OK` |
| | `GET` | `/api/customers/search` | `ADMIN` | Search by `?username=` or `?email=` | `200 OK` |
| | `POST` | `/api/customers` | `ADMIN` | Create customer with password & optional role | `201 Created` |
| | `PUT` | `/api/customers/{id}` | Owner / `ADMIN` | Full profile update | `200 OK` |
| | `PATCH` | `/api/customers/{id}` | Owner / `ADMIN` | Partial profile update | `200 OK` |
| | `DELETE` | `/api/customers/{id}` | Owner / `ADMIN` | Delete customer (cascades campaigns & donations) | `204 No Content` |
| **Favourites (M:N)** | `GET` | `/api/customers/{id}/favourites` | Owner / `ADMIN` | Get customer's favourited campaigns | `200 OK` |
| | `POST` | `/api/customers/{id}/favourites/{fundraisingId}` | Owner / `ADMIN` | Add campaign to favourites | `204 No Content` |
| | `DELETE`| `/api/customers/{id}/favourites/{fundraisingId}` | Owner / `ADMIN` | Remove campaign from favourites | `204 No Content` |
| **Fundraisings** | `GET` | `/api/fundraisings` | Public | List all fundraising campaigns | `200 OK` |
| | `GET` | `/api/fundraisings/{id}` | Public | Get campaign by UUID | `200 OK` |
| | `POST` | `/api/fundraisings` | Authenticated | Create campaign (defaults creator to JWT user) | `201 Created` |
| | `PUT` | `/api/fundraisings/{id}` | Owner / `ADMIN` | Full update of campaign | `200 OK` |
| | `PATCH` | `/api/fundraisings/{id}` | Owner / `ADMIN` | Partial update of campaign | `200 OK` |
| | `DELETE` | `/api/fundraisings/{id}` | Owner / `ADMIN` | Delete campaign (cascades donations & favourites) | `204 No Content` |
| | `GET` | `/api/fundraisings/{id}/favoured` | `ADMIN` | Get users who favourited campaign | `200 OK` |
| **Analytics** | `GET` | `/api/fundraisings/{id}/top-donors` | Public | Top-N donors ranked by total sum | `200 OK` |
| **Donations** | `GET` | `/api/donations` | Public | List donations (`?customerId=`, `?fundraisingId=`) | `200 OK` |
| | `GET` | `/api/donations/{id}` | Public | Get donation by UUID | `200 OK` |
| | `POST` | `/api/donations` | Authenticated | Submit donation (defaults donor to JWT user) | `201 Created` |
| | `PUT` | `/api/donations/{id}` | Owner / `ADMIN` | Full update of donation | `200 OK` |
| | `PATCH` | `/api/donations/{id}` | Owner / `ADMIN` | Partial update of donation | `200 OK` |
| | `DELETE` | `/api/donations/{id}` | Owner / `ADMIN` | Delete donation | `204 No Content` |

---

## 🧪 Automated Testing Strategy

The test suite comprises **77 automated tests** covering the entire system across **3 distinct architectural tiers** using JUnit 5, Mockito, Spring Data JPA Test, and MockMvc:

1. **Unit Tests (Service Layer in Isolation)**:
   - `AuthServiceImplTest`, `CustomerServiceImplTest`, `FundraisingServiceImplTest`, `DonationServiceImplTest`, `FavouriteServiceImplTest`.
   - Built with Mockito (`@ExtendWith(MockitoExtension.class)`, `@Mock`, `@InjectMocks`).
   - Verifies isolated business logic, JWT authentication/registration flows, validations, and custom exception handling (`CustomerAlreadyExistsException`, `EntityNotFoundException`).
2. **Integration Tests (Persistence Layer)**:
   - `FundraisingRepositoryIntegrationTest`, `CustomerRepositoryIntegrationTest`, `DonationRepositoryIntegrationTest`.
   - Built with `@DataJpaTest` against an in-memory SQL database.
   - Validates entity mappings, foreign key constraints, Many-to-Many associations, and **executes the JPQL Top-5 donors query**.
3. **System & Context Tests (End-to-End via HTTP API)**:
   - `AuthAndAuthorizationSystemTest`, `CustomerControllerSystemTest`, `FundraisingControllerSystemTest`, `DonationControllerSystemTest`, `SpaForwardControllerSystemTest`, `FundraisingApplicationTests`.
   - Built with `@SpringBootTest` and `@AutoConfigureMockMvc`.
   - Validates the entire pipeline: HTTP Requests $\to$ Security Filters $\to$ Controllers $\to$ Services $\to$ DB, verifying RBAC rules, SPA route forwarding, status codes (`201`, `200`, `204`, `400`, `401`, `403`, `404`, `409`), and `Location` headers.

### Executing Tests
```bash
cd app
./gradlew test          # macOS / Linux
.\gradlew.bat test      # Windows
```

---

## 🚀 Quick Start & Local Deployment

### Option 1: Docker Compose (Recommended)
Spins up the Spring Boot app, PostgreSQL 16 database, and Adminer web GUI:

```bash
docker compose up --build
```

- **Web Frontend (SPA)**: `http://localhost:8080/`
- **Default Admin Login**: username `admin` / password `admin123` (seeded automatically on first startup; override via `APP_ADMIN_USERNAME`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`)
- **Backend API**: `http://localhost:8080/api`
- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI Schema**: `http://localhost:8080/api-docs`
- **Adminer DB Manager**: `http://localhost:8081` (System: `PostgreSQL`, Server: `db`, Username: `admin`, Password: `admin`, Database: `fundraising_db`)

### Option 2: Local Gradle Run
Ensure PostgreSQL is running on port `5432` with database `fundraising_db` and credentials `admin` / `admin` (or override via `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`):

```bash
cd app
./gradlew bootRun          # macOS / Linux
.\gradlew.bat bootRun      # Windows
```

### Optional: Seed Realistic Demo Data
With the server running on `http://localhost:8080`, you can populate sample users, campaigns, donations, and favourites using the included Python script:

```bash
python scripts/seed_demo_data.py
```

---

## 🏆 Architecture & Feature Highlights

| Capability / Feature | Status | Engineering Implementation |
|---|:---:|---|
| **3 Domain Entities & CRUD** | ✅ | `Customer`, `Fundraising`, `Donation` with full CRUD operations |
| **Many-to-Many Relationship (M:N)** | ✅ | `Customer` $\leftrightarrow$ `Fundraising` via `favourite_customer_fundraising` |
| **4 Database Tables** | ✅ | `customer`, `fundraising`, `donation`, `favourite_customer_fundraising` |
| **Persistent Relational Database** | ✅ | PostgreSQL 16 production-grade server in Docker Compose |
| **Real-Time Aggregation (JPQL)** | ✅ | `findTopDonorsByFundraisingId` (JOIN + GROUP BY + SUM + ORDER BY) |
| **Three-Tier Architecture** | ✅ | Strict separation: Controllers $\to$ Services $\to$ Repositories |
| **RESTful Standards & Location Header** | ✅ | Semantic HTTP methods, `201 Created` with `Location`, `ProblemDetail` (RFC 7807) |
| **OpenAPI / Swagger Documentation** | ✅ | Interactive Swagger UI (`/swagger-ui.html`) and OpenAPI JSON (`/api-docs`) |
| **Endpoint Documentation** | ✅ | Semantic operation summaries, parameters, and status code descriptions |
| **Clean Javadoc Documentation** | ✅ | Concise documentation on all public service interface methods |
| **Decoupled DTO Model** | ✅ | Immutable Java `record` classes for requests and responses |
| **Automated Testing Suite (3 Levels)** | ✅ | 77 automated tests across Unit (Mockito), Integration (`@DataJpaTest`), and System (`MockMvc`) |
| **Dockerized Infrastructure** | ✅ | Multi-stage Dockerfile and Docker Compose orchestration |
