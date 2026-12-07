# RentFair 2.0

A rental price fairness and affordability platform with deterministic financial calculations and an AI advisor.

Built for the SerpApi India Hackathon and extended for Arthaton 2026 (AI for Finance).

---

## Why This Project

Urban renters—especially in fast-moving markets like Bengaluru—face two disconnected blind spots before signing a lease: **price opacity** across fragmented rental portals, and **cash-flow fragility** caused by multi-month security deposits, society maintenance, commute overhead, and renewal rent hikes. Most portals stop at listing discovery, while naive "AI calculators" risk hallucinating financial percentages.

**Key Design Decision:** In RentFair 2.0, **all money math is deterministic using Java `BigDecimal`** (`RoundingMode.HALF_UP`). Every housing budget, cash-flow ratio, upfront move-in capital drain calculation, and 4-scenario stress test runs inside pure Java services before an AI prompt is ever built. **Google Gemini (`gemini-3.8-flash`) is used only to explain verified results and answer tenant questions—never to compute numbers**—and **a deterministic rule-based advisor (`RuleBasedFinancialAdvisorService`) automatically takes over** whenever `GEMINI_API_KEY` is missing, rate-limited, or unavailable.

---

## Features

- **Smart Housing Budget Planner** — Computes sustainable rent ceilings from net monthly income, itemized living overhead (food, transport, utilities, debt/EMIs, other), savings targets, and customizable ratios (`10%–60%`), comparing Conservative (`25%`), Balanced (`30%`), Stretched (`35%`), and Custom budget tiers with emergency fund runway metrics.
- **Lease Affordability Analyzer (Monthly Outflow vs. Upfront Move-In Drain)** — Evaluates any rental across two financial dimensions: recurring monthly cash-flow burden (rent + maintenance + utilities + commute vs. disposable income and savings target) and Day-1 liquid capital drain (security deposit + first month rent + brokerage + moving costs vs. liquid reserves). Supports side-by-side ranking for up to 4 candidate properties.
- **Financial Stress Testing (4 Scenarios Including Combined Crisis)** — Simulates adverse financial shocks (`-15%` income cut, `+10%` rent escalation, `+20%` utility & commute inflation, plus a simultaneous **Compound Crisis**) with customizable shock percentages to surface post-shock emergency runway and insolvency risk grades (`HIGHLY_RESILIENT` to `CRITICAL_DEFICIT`).
- **AI Financial Advisor with Deterministic Fallback** — Generates grounded lease diagnoses, risk breakdowns, tactical negotiation points, and interactive natural-language Q&A via Google Gemini (`gemini-3.8-flash`) with prompt-injection sanitization, explicit provenance badges (`GEMINI_AI` vs. `RULE_BASED_FALLBACK`), and zero-downtime rule-based failover.
- **Rental Price Fairness Analysis & Market Benchmarks** — Aggregates cross-portal Google Search listings via SerpApi, cleans unstructured snippets without fabricating missing fields, excludes the target listing from its own peer cluster, applies a 4-tier comparable cascade, and flags outliers using **Median and Tukey Interquartile Range (`1.5 × IQR`) fences** alongside cross-locality market comparisons.

---

## Tech Stack

- **Backend:** Java 21, Spring Boot 3.3.4 (Spring Web `RestClient`, Spring Data JPA, Jakarta Bean Validation, Spring Cache), Bucket4j 8.10.1 + Caffeine (rate limiting), `dotenv-java`
- **Database & Migrations:** PostgreSQL (production), H2 in `MODE=PostgreSQL` (zero-Docker local dev), HikariCP, Flyway (`V1`–`V3` versioned migrations)
- **AI & External Data:** Google Gemini API (`gemini-3.8-flash`), SerpApi (Google Search engine for live rental aggregation)
- **Frontend:** React 18.3, TypeScript 5.6, Vite 6.0, Tailwind CSS 3.4, Lucide Icons
- **Deployment & Tooling:** Multi-stage Docker (`Dockerfile`, `docker-compose.yml`), Vercel static config (`vercel.json`), JUnit 5 + Mockito, Node `node:test`

---

## Architecture Overview

The Spring Boot backend is structured into clean, single-responsibility layers:

1. **Perimeter Filters (`RateLimitingFilter`, `AppConfig.corsFilter`)** — Handles CORS preflight and enforces per-IP Bucket4j token-bucket limits backed by bounded Caffeine caches and spoof-resistant `ClientIpResolver` IP parsing.
2. **REST Controllers (`com.rentfair.controller.*`)** — Expose `/api/v1/finance/*`, `/api/rentals/search`, `/api/v1/market-baseline`, `/api/v1/market-comparison`, and `/api/health/*` endpoints with Jakarta `@Valid` input checks and centralized `GlobalExceptionHandler` error formatting.
3. **Deterministic Finance & Fairness Services (`com.rentfair.service.*`)** — `BudgetCalculationService`, `AffordabilityCalculationService`, and `HousingStressTestService` execute `BigDecimal` math; `FairnessEngineService`, `MarketBaselineService`, and `MarketComparisonService` compute comparable-cluster medians and Tukey IQR statistics.
4. **AI Orchestration & Provider Layer (`AiFinancialAdvisorService`, `GeminiLlmProvider`, `RuleBasedFinancialAdvisorService`)** — Combines verified math into `AdvisorCalculationReferencesDto`, sanitizes user Q&A input, calls Gemini over HTTPS `RestClient`, locks verdicts deterministically, and fails over cleanly to rule-based advisory.
5. **Ingestion & Persistence (`SerpApiClient`, `SerpApiResultParser`, `RentalListingRepository`, `SearchQueryRepository`)** — Fetches search results behind a global outbound Bucket4j limiter, extracts attributes with regex gates, and persists listings/audit queries via Flyway-governed JPA repositories.

```mermaid
flowchart LR
    UI["React 18 + TypeScript SPA"] -->|HTTP / JSON| Filters["CORS + Bucket4j RateLimitingFilter"]
    Filters --> Controllers["REST Controllers (@RestController)"]

    Controllers --> Finance["Deterministic Finance Engines\n(Java BigDecimal: Budget, Affordability, Stress Test)"]
    Controllers --> Fairness["FairnessEngineService\n(4-Tier Clustering + Tukey IQR)"]
    Controllers --> Advisor["AiFinancialAdvisorService"]

    Advisor --> Finance
    Advisor -->|"Verified Math Context\n(Prompt Sanitized)"| Gemini["GeminiLlmProvider\n(gemini-3.8-flash)"]
    Advisor -.->|"Missing Key / 429 / Timeout\nAutomatic Failover"| Fallback["RuleBasedFinancialAdvisorService"]

    Fairness --> Serp["SerpApiClient (+Outbound Bucket)\n& SerpApiResultParser"]
    Controllers --> DB[("PostgreSQL / H2\n(Flyway V1–V3)")]
```

---

## Screenshots

| Smart Housing Budget Planner | Lease Affordability Analyzer | Financial Stress Test & AI Advisor |
| :---: | :---: | :---: |
| ![Housing Budget Planner](docs/screenshots/housing-budget.png) | ![Lease Affordability](docs/screenshots/lease-affordability.png) | ![AI Advisor & Stress Test](docs/screenshots/stress-test-advisor.png) |

---

## Prerequisites

- **Java Development Kit (JDK):** 21+
- **Apache Maven:** 3.9+ (`mvn` on PATH)
- **Node.js & npm:** Node 22.6+ (native TypeScript `node --test` support; tested with Node 26.1)
- **PostgreSQL:** Optional (defaults to embedded H2 in `MODE=PostgreSQL` for zero-setup local development)

---

## Local Setup

### 1. Clone & Configure Environment Variables

```bash
git clone https://github.com/p-Abhi2006/RentFair.git
cd RentFair
cp .env.example .env
```

- Edit `.env` with your local values (or leave `GEMINI_API_KEY` and `SERPAPI_API_KEY` blank to evaluate fallback advisor mode and frontend Demo Dataset mode).
- Optional backend property overrides can be placed in `backend/src/main/resources/application-local.properties` (see [`backend/src/main/resources/application-example.properties`](backend/src/main/resources/application-example.properties)). Never commit real secrets.

### 2. Database Setup

No external database is required locally—Spring Boot runs embedded H2 in PostgreSQL compatibility mode and automatically executes Flyway migrations (`V1`–`V3`) on startup.

To run against local or cloud **PostgreSQL** instead, set these in `.env`:

```ini
DATABASE_URL=jdbc:postgresql://localhost:5432/rentfair
DATABASE_USERNAME=postgres
DATABASE_PASSWORD=your_postgres_password_here
DATABASE_DRIVER=org.postgresql.Driver
```

### 3. Run the Backend (`http://localhost:8080`)

```bash
cd backend
mvn spring-boot:run
```

*(From repo root, you can also run `mvn -f backend/pom.xml spring-boot:run`.)*

### 4. Run the Frontend (`http://localhost:3000`)

In a second terminal from the repository root:

```bash
npm install
npm run dev
```

*(On Windows PowerShell if script execution policy restricts `npm.ps1`, run `npm.cmd install` and `npm.cmd run dev`.)*

Open `http://localhost:3000` in your browser. If port 3000 is busy, Vite picks another port (e.g. 3001). Add it to `CORS_ALLOWED_ORIGINS` in `.env` and restart the backend. Note that the frontend also provides a built-in **Explore Demo Dataset** mode on the landing page for offline walkthroughs without live SerpApi credits.

---

## Running Tests & Production Builds

### Backend Tests (JUnit 5 + Mockito) & Package Build

```bash
cd backend
mvn clean test package
```

### Frontend TypeScript Tests & Production Build

```bash
# Type-check and production Vite build
npm run build

# Run offline unit & UI verification tests (no backend required)
npm test

# Run live frontend-to-backend integration tests (requires Spring Boot backend running on port 8080)
npm run test:e2e
```

*(On Windows PowerShell, use `npm.cmd run build`, `npm.cmd test`, and `npm.cmd run test:e2e`.)*

---

## Environment Variables

| Variable | Default Value | Required | Description |
| :--- | :--- | :--- | :--- |
| `PORT` | `8080` | No | Backend HTTP port. |
| `GEMINI_API_KEY` | *(empty)* | Optional | Google Gemini API key. If omitted/invalid, `AiFinancialAdvisorService` fails over automatically to `RuleBasedFinancialAdvisorService`. |
| `GEMINI_MODEL` | `gemini-3.8-flash` | No | Gemini model identifier used by `GeminiLlmProvider`. |
| `GEMINI_BASE_URL` | `https://generativelanguage.googleapis.com/v1beta/models` | No | Base URL for Gemini REST calls. |
| `SERPAPI_API_KEY` | *(empty)* | Optional* | SerpApi key for live rental searches (*required for live `/api/rentals/search` & `/api/v1/market-comparison`; UI Demo Mode works without it). |
| `DATABASE_URL` | `jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL` | No | JDBC or `postgres://` URI (`DatabaseConfig` converts cloud `postgres://` URIs automatically). |
| `DATABASE_USERNAME` | `sa` | No | Database username. |
| `DATABASE_PASSWORD` | *(empty)* | No | Database password. |
| `DATABASE_DRIVER` | `org.h2.Driver` | No | JDBC driver class (`org.postgresql.Driver` when using JDBC PostgreSQL URLs). |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173,http://localhost:4173` | No | Comma-separated allowed browser origins. |
| `VITE_API_BASE_URL` | `http://localhost:8080` (dev) / `""` (prod) | No | Backend API base URL consumed by the React client. |

---

## Project Structure

```text
RentFair/
├── backend/
│   ├── .env.example
│   ├── pom.xml                                  # Maven dependencies (Java 21, Spring Boot 3.3.4, Flyway, Bucket4j)
│   └── src/
│       ├── main/
│       │   ├── java/com/rentfair/
│       │   │   ├── RentFairApplication.java     # Spring Boot entrypoint + dotenv loader
│       │   │   ├── ai/                          # LlmProvider interface, GeminiLlmProvider, OpenAiLlmProvider (stub)
│       │   │   ├── client/                      # SerpApiClient (+ outbound Bucket4j limiter) & SerpApi DTOs
│       │   │   ├── config/                      # AppConfig, DatabaseConfig, GeminiProperties, RateLimitProperties, SpaWebMvcConfig
│       │   │   ├── controller/                  # Affordability, Budget, AiFinancialAdvisor, RentalSearch, MarketBaseline, MarketComparison, Health
│       │   │   ├── dto/                         # Rental DTOs + finance/ financial DTO contracts
│       │   │   ├── exception/                   # GlobalExceptionHandler & typed domain exceptions
│       │   │   ├── model/                       # RentalListingEntity, SearchQueryEntity
│       │   │   ├── ratelimit/                   # RateLimitingFilter, RateLimitRegistry, ClientIpResolver
│       │   │   ├── repository/                  # Spring Data JPA repositories
│       │   │   ├── service/                     # Budget, Affordability, HousingStressTest, AiAdvisor, RuleBasedAdvisor, FairnessEngine, Market*
│       │   │   └── util/                        # RentalQueryBuilder & SerpApiResultParser
│       │   └── resources/
│       │       ├── application.properties
│       │       ├── application-example.properties
│       │       └── db/migration/                # Flyway V1, V2, V3 SQL scripts
│       └── test/java/com/rentfair/              # Backend unit & integration test suites
├── docs/
│   └── screenshots/                             # UI screenshot assets
├── public/                                      # Static favicon & SPA redirects
├── src/
│   ├── components/
│   │   ├── common/                              # FairnessBadge, FairnessScoreGauge, MarketPositionScale, PriceDistributionChart, FeedbackWidget
│   │   ├── compare/                             # ComparisonTable
│   │   ├── finance/                             # AiFinancialAdvisorPanel, AiAdvisorQna, HousingStressTestDashboard, FinancialProvenanceBadge
│   │   ├── landing/                             # HeroSection
│   │   ├── layout/                              # Navbar, Footer
│   │   ├── listings/                            # RentalCard, ListingModal
│   │   └── search/                              # SearchPanel
│   ├── data/                                    # Verified Whitefield demo dataset
│   ├── pages/                                   # Overview, HousingBudget, RentalAffordability, AiAdvisor, ExploreRentals, Compare, MarketCompare, Saved, Insights, About
│   ├── services/                                # rentalService.ts, financeService.ts
│   ├── types/                                   # rental.ts, finance.ts
│   └── utils/                                   # formatters.ts
├── tests/                                       # TypeScript verification test suites
├── .env.example
├── Dockerfile                                   # Multi-stage build (Node 20 + Maven + Temurin 21 JRE Alpine)
├── docker-compose.yml
├── package.json
├── vercel.json
└── vite.config.ts
```

---

## Honest Limitations & Future Work

- **Gemini availability:** The free tier returns occasional 503/429 errors under load. `GeminiLlmProvider` retries transient errors twice (1s, 2s), then the rule-based advisor takes over.
- **Snippet-Level Rental Parsing:** Because SerpApi returns Google Search organic snippets (`~150–300` characters) rather than full portal detail pages, carpet area (`carpetAreaSqft`) and deposit amounts are sometimes absent (`PARTIAL` extraction status). RentFair preserves `null` instead of fabricating values.
- **Unbounded Search Cache:** `AppConfig` uses Spring's `ConcurrentMapCacheManager` for `rentalSearches` without a TTL expiration (`marketBaselines` cache is declared but not yet wired). Replacing it with a TTL-bounded Caffeine or Redis cache is a planned improvement.
- **No User Authentication or Cloud Profile Sync:** There is no login/JWT layer; saved listings, favorite localities, and feedback ratings persist solely in browser `localStorage`.
- **Single-Record Comparable Median Gap:** `comparableMedianRent` is computed and returned on live `/api/rentals/search` responses, but is not yet stored as a column in `rental_listings`, so individual `/api/v1/rentals/{id}` lookups return `comparableMedianRent: null`.
- **Rate-Limit Filter Scope:** `RateLimitingFilter` applies Bucket4j per-IP token buckets across all API tiers (`search`, `comparison`, `database`, `health`, `ai-advisor`, and `finance` covering `/budget*`, `/affordability*`, and `/stress-test`). Buckets reside in per-instance in-memory Caffeine caches rather than a shared Redis store, so multi-replica deployments enforce limits per instance.
- **Stubbed OpenAI Provider:** `OpenAiLlmProvider` is a placeholder stub demonstrating multi-provider extensibility (`LlmProvider`) and is not wired as an active runtime provider.
- **No ML Regression Yet:** Fair-rent benchmarking currently relies on statistical medians and Tukey IQR corridors rather than a trained multivariate/hedonic regression model accounting for building age, floor level, or transit distance.
