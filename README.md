# RentFair 2.0 — Rental Affordability & Financial Intelligence Platform

> **Arthaton 2026 Submission** | **Theme: AI for Finance**  
> *Deterministic Financial Engineering Meets Grounded Generative AI for Tenant Housing Decisions.*

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.4-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-18.3-blue.svg)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.6-blue.svg)](https://www.typescriptlang.org/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-3.4-38bdf8.svg)](https://tailwindcss.com/)
[![Gemini](https://img.shields.io/badge/Google%20Gemini-gemini--1.5--flash-8e75c2.svg)](https://ai.google.dev/)
[![Tests](https://img.shields.io/badge/Tests-182%20Backend%20%7C%2051%20Frontend-success.svg)](#testing--verification)

---

## Video Demonstration

📺 **[Watch the Video Demo](<INSERT_YOUTUBE_DEMO_LINK_HERE>)**  
*(Replace `<INSERT_YOUTUBE_DEMO_LINK_HERE>` with your public Arthaton 2026 YouTube submission link)*

---

## Executive Summary

RentFair 2.0 is an **AI-powered Rental Affordability & Financial Intelligence Platform** developed for Arthaton 2026 under the **AI for Finance** track.

In urban real estate markets across India (Bangalore, Mumbai, NCR, Hyderabad, Pune), tenants face severe informational asymmetries:
- **Opaque Broker Pricing & Artificial Markups**: Advertised rents often deviate significantly from localized micro-market baselines without transparent comparables.
- **Hidden Cost-of-Living Blind Spots**: Renters evaluate monthly rent in isolation, ignoring society maintenance charges, utility variations, commute friction, and upfront move-in capital drain (brokerage, deposits, furnishings).
- **Zero Financial Resilience Modeling**: Leases are signed without stress-testing cash reserves against potential income shocks, annual rent escalations, or unexpected household emergencies.

**RentFair 2.0 solves this crisis** through a dual-engine architecture:
1. **Deterministic Java Financial Engine (`BigDecimal`)**: Executes mathematically rigorous, audit-proof calculations for affordability ceilings, multi-tier budget allocations, move-in capital drain, and multi-scenario economic stress testing.
2. **Grounded AI Financial Advisor (Google Gemini `gemini-1.5-flash`)**: Synthesizes verified financial facts into tailored, plain-language lease diagnoses, tactical negotiation leverage, and interactive Q&A—with strict zero-hallucination guardrails and seamless fallback to rule-based intelligence.

---

## Key Features

### 1. Deterministic Housing Budget Calculator
- **50/30/20 & Custom Ratio Frameworks**: Computes safe housing affordability ceilings based on verified net monthly income, living expenses, existing debt obligations, and target savings.
- **Multi-Tier Allocation Comparison**: Evaluates lease compatibility across **Conservative (25%)**, **Standard (30%)**, and **Stretched (35%)** income tiers.
- **Living Expense & Savings Runway**: Calculates remaining disposable cash flow, savings surplus/shortfall, and emergency fund runway in months.

### 2. Move-In Capital Drain & Dual-Dimension Affordability
- **Recurring Monthly Cash-Flow vs. Upfront Capital Outlay**: Evaluates whether a tenant has both the monthly cash flow to sustain rent *and* the upfront liquid capital to survive security deposits, broker commissions, and setup expenses.
- **Post-Move-In Safety Buffer**: Quantifies liquid savings drain and post-move-in emergency runway.
- **Multi-Property Comparison**: Benchmarks up to 4 rental properties side-by-side against a single tenant financial profile, generating objective rankings and savings projections.

### 3. Deterministic Housing Stress Testing
- Simulates four adverse economic scenarios with zero floating-point imprecision:
  - **Income Reduction (-15%)**: Tests resilience against variable pay cuts, corporate layoffs, or freelance client loss.
  - **Rent Escalation (+10%)**: Models annual lease renewal hikes against stagnant earnings.
  - **Utility & Commute Inflation (+20%)**: Stresses secondary housing outflows against inflationary pressure.
  - **Compound Crisis**: Simulates simultaneous income reduction and rent escalation to determine bankruptcy runway.

### 4. Grounded AI Financial Advisor (Google Gemini)
- **Model**: Powered by `gemini-1.5-flash` with backend-only API key encapsulation.
- **Zero-Arithmetic AI**: The LLM is strictly forbidden from performing mathematical calculations; it explains, contextualizes, and advises upon pre-verified mathematical proofs.
- **Interactive Tenant Q&A**: Answers natural-language tenant inquiries with prompt-injection defense and grounded context.
- **Dual-Mode Provenance & Transparent Fallback**: Every AI response explicitly states its provenance (`GEMINI_AI` or `RULE_BASED_FALLBACK`), ensuring 100% platform availability even without an API key or under rate limits.

### 5. Rental Price Fairness Engine & Comparable Benchmarks
- **Tukey Interquartile Range (IQR) Outlier Fencing**: Separates genuine statistical outliers ($Q1 - 1.5 \times IQR$, $Q3 + 1.5 \times IQR$) from continuous distribution variance.
- **4-Tier Comparable Matching Cascade**:
  - *Tier 1*: Exact locality + Exact BHK + Compatible Property Type + Area within $\pm30\%$
  - *Tier 2*: Exact locality + Exact BHK + Compatible Property Type (Area relaxed)
  - *Tier 3*: Exact locality + Exact BHK (Property Type relaxed)
  - *Tier 4*: Exact locality (BHK relaxed)
- **Strict Target Exclusion**: The evaluated listing is rigorously excluded from its own comparable cluster to eliminate circular bias.
- **Unified Benchmark Metric**: Rental cards, comparison tables, and modals display the exact comparable-cluster median (`comparableMedianRent`) that drives the fairness percentage.

---

## System Architecture

```mermaid
flowchart TD
    User([Tenant / User Browser])
    
    subgraph Frontend ["Frontend (React 18 + TypeScript + Vite)"]
        UI_Search[Rental Discovery & Fairness]
        UI_Budget[Housing Budget Planner]
        UI_Afford[Lease Affordability Evaluator]
        UI_Stress[Housing Stress Test Dashboard]
        UI_AI[Grounded AI Financial Advisor]
    end

    subgraph Backend ["Backend (Spring Boot 3.3.4 + Java 21)"]
        Ctrl_Afford[AffordabilityController]
        Ctrl_Budget[BudgetController]
        Ctrl_Advisor[AiFinancialAdvisorController]
        Ctrl_Search[RentalSearchController]
        Ctrl_Baseline[MarketBaselineController]
        
        subgraph DeterministicEngine ["Deterministic Financial Engine (Java BigDecimal)"]
            Svc_Budget[BudgetCalculationService]
            Svc_Afford[AffordabilityCalculationService]
            Svc_Stress[HousingStressTestService]
            Svc_Fairness[FairnessEngineService]
        end
        
        subgraph AiLayer ["AI Advisory & Resilience Layer"]
            Svc_AiOrch[AiFinancialAdvisorService]
            Prov_Gemini[GeminiLlmProvider\ngemini-1.5-flash]
            Prov_Fallback[RuleBasedFinancialAdvisorService\nDeterministic Fallback]
        end
        
        subgraph Protection ["Security & Reliability"]
            RL[Bucket4j Token Bucket Rate Limiting]
            PI[Prompt Injection Sanitizer]
        end
    end

    subgraph External ["External Services & Data"]
        GeminiAPI[Google Gemini API]
        SerpAPI[SerpApi Google Engine]
        DB[(PostgreSQL / In-Memory H2)]
    end

    User <--> Frontend
    Frontend <--> |REST API / JSON| Backend
    
    Ctrl_Budget --> Svc_Budget
    Ctrl_Afford --> Svc_Afford
    Ctrl_Search --> Svc_Fairness
    Ctrl_Advisor --> Svc_AiOrch
    
    Svc_AiOrch --> Svc_Afford
    Svc_AiOrch --> Svc_Stress
    Svc_AiOrch --> PI
    PI --> Prov_Gemini
    PI -.->|Failover / No Key| Prov_Fallback
    
    Prov_Gemini -->|Backend HTTPS| GeminiAPI
    Ctrl_Search -->|Cached & Throttled| SerpAPI
    Backend --> DB
```

---

## Deterministic Financial Engine vs. AI Advisory

A foundational principle of RentFair 2.0 is the **strict architectural separation between mathematical computation and natural-language explanation**:

```
+---------------------------------------------------------------------------------+
|                     TENANT FINANCIAL DECISION PIPELINE                          |
+---------------------------------------------------------------------------------+
|                                                                                 |
|  1. INPUT DATA                                                                  |
|     Monthly Income, Savings, Fixed Debts, Property Rent, Deposit, Commute       |
|                                     │                                           |
|                                     ▼                                           |
|  2. DETERMINISTIC ENGINE (Java 21 BigDecimal — HALF_UP Rounding)                |
|     • Net Rent-to-Income Ratio = (Rent / Income) * 100                          |
|     • Total Housing Outflow = Rent + Maintenance + Utilities + Commute          |
|     • Upfront Move-In Drain = Deposit + Brokerage + Moving Costs                |
|     • Emergency Runway = Remaining Savings / Stressed Monthly Expenses          |
|     • Stress Scenarios: -15% Income, +10% Rent, +20% Inflation                  |
|                                     │                                           |
|                                     ▼                                           |
|  3. VERIFIED PROOF OBJECT (AdvisorCalculationReferencesDto)                     |
|     Immutable, audit-ready data contract of all numbers and percentages        |
|                                     │                                           |
|                                     ▼                                           |
|  4. GROUNDED GEMINI PROMPT INJECTION (gemini-1.5-flash)                         |
|     System Instruction: "Never calculate arithmetic. Quote exact verified       |
|     numbers from context. Focus on lease negotiation and risk diagnosis."       |
|                                     │                                           |
|                 ┌───────────────────┴───────────────────┐                       |
|                 ▼                                       ▼                       |
|     [Primary: GEMINI_AI]                   [Fallback: RULE_BASED_FALLBACK]      |
|     Natural language diagnosis,             Structured, rule-based diagnostic   |
|     negotiation leverage & risk advice      bulletins with zero external calls   |
|                 │                                       │                       |
|                 └───────────────────┬───────────────────┘                       |
|                                     ▼                                           |
|  5. PROVENANCED RESPONSE TO TENANT                                              |
|     UI renders AI advice alongside verified math and explicit provenance badge  |
+---------------------------------------------------------------------------------+
```

### Why LLMs Must Not Calculate Financial Numbers
- **Probabilistic Imprecision**: LLMs predict likely tokens; they do not perform arithmetic. Asking an LLM to divide monthly rent by net income produces hallucinations, rounding inconsistencies, and misleading advice.
- **Regulatory Integrity**: Financial applications require deterministic repeatability. If two tenants have identical financial profiles, their affordability score and runway calculations must be identical to the exact paisa.
- **RentFair's Solution**: All numbers, ratios, and stress simulations are computed deterministically in Java before any AI prompt is constructed. The AI is used exclusively for what it does best: contextual reasoning, natural-language explanation, and strategic lease negotiation advice.

---

## Gemini AI Integration Details

| Parameter | Configuration | Source Reference |
| :--- | :--- | :--- |
| **Model** | `gemini-1.5-flash` | `backend/src/main/resources/application.properties` (`gemini.model`) |
| **API Endpoint** | `https://generativelanguage.googleapis.com/v1beta/models` | `GeminiProperties.java` |
| **Key Handling** | Server-side only via `GEMINI_API_KEY` | Zero frontend exposure; rejected from client network traces |
| **Temperature** | `0.2` (Low temperature for maximum factual fidelity) | `application.properties` |
| **Max Tokens** | `1024` | `application.properties` |
| **Timeout** | `15 seconds` with bounded client connections | `application.properties` |
| **Fallback** | `RuleBasedFinancialAdvisorService` | Instant failover on HTTP 429, 5xx, timeouts, or empty key |
| **Injection Guard** | Regex sanitizer matching prompt manipulation patterns | `AiFinancialAdvisorService.java` |

---

## Complete API Reference

All backend endpoints are prefixed with `/api/v1` (with backward-compatible aliases supported).

### Financial Affordability & Housing Budget
| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/finance/budget/calculate` | Computes 50/30/20 housing budget, affordability ceilings, and categorical living expense breakdown. *(Alias: `/api/v1/finance/budget`)* |
| `POST` | `/api/v1/finance/affordability/evaluate` | Evaluates single property recurring cash flow and upfront move-in capital drain. *(Alias: `/api/v1/finance/affordability`)* |
| `POST` | `/api/v1/finance/affordability/compare` | Compares up to 4 rental properties against a single tenant financial profile. |

### AI Financial Advisory & Stress Testing
| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/finance/advisor/diagnose` | Generates grounded AI lease diagnosis, negotiation leverage, and risk mitigation plan. |
| `POST` | `/api/v1/finance/advisor/ask` | Answers natural-language tenant financial questions grounded in verified arithmetic. |
| `POST` | `/api/v1/finance/advisor/stress-test` | Executes deterministic 4-scenario financial stress testing (-15% income, +10% rent, +20% inflation, compound). *(Aliases: `/api/v1/finance/stress-test`, `/api/v2/finance/stress-test`)* |

### Rental Discovery & Market Fairness
| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/rentals/search` | Searches rental listings with SerpApi Google Engine, extracts attributes, and calculates Tukey fairness scores. *(Alias: `/api/v1/rentals`)* |
| `GET` | `/api/v1/rentals/{id}` | Fetches detailed listing record by ID. |
| `GET` | `/api/v1/rentals/compare` | Fetches multiple listings by comma-separated IDs for side-by-side comparison. |
| `GET` | `/api/v1/market-baseline` | Returns statistical median and IQR baseline metrics for a locality and BHK. *(Alias: `/api/market-baseline`)* |
| `POST` | `/api/v1/market-comparison` | Compares rental market baselines across multiple localities. *(Aliases: `/api/market-comparison`, `GET /api/v1/market-comparison`)* |

### System Health & Observability
| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/health` | Comprehensive health check with uptime, database status, and SerpApi configuration status. |
| `GET` | `/api/health/readiness` | Dependency readiness probe validating database connectivity (HTTP 200 / HTTP 503). |
| `GET` | `/api/health/liveness` | Lightweight zero-dependency liveness probe confirming Tomcat and Spring context state. |

---

## Technology Stack

### Backend
- **Language**: Java 21 (LTS)
- **Framework**: Spring Boot 3.3.4 (Spring Web, Spring Data JPA, Spring Validation, Spring Cache)
- **Database Migrations**: Flyway 10.x
- **Persistence**: PostgreSQL (production) / H2 in-memory in PostgreSQL compatibility mode (zero-Docker local dev)
- **Rate Limiting**: Bucket4j 8.10.1 (Token Bucket algorithm) + Caffeine in-memory cache
- **Environment Management**: Dotenv-Java 3.1.0

### Frontend
- **Framework**: React 18.3.1
- **Language**: TypeScript 5.6.3
- **Build Tool**: Vite 6.0.3
- **Styling**: Tailwind CSS 3.4.16 with PostCSS and Autoprefixer
- **UI Components & Icons**: Lucide React 0.469.0, clsx 2.1.1, tailwind-merge 2.6.0

---

## Prerequisites & Step-by-Step Local Setup

### Prerequisites
- **Java Development Kit (JDK)**: Version 21 or higher ([Eclipse Temurin 21](https://adoptium.net/) recommended)
- **Node.js**: Version 18.x or higher ([Node.js LTS](https://nodejs.org/))
- **Maven**: Version 3.9+ (or use the included Maven wrapper `mvnw` / `mvnw.cmd`)
- **Git**: Installed and available on system PATH

---

### Step 1: Clone the Repository
```bash
git clone https://github.com/abhinavanilbhardwaj/rentfair.git
cd rentfair
```

---

### Step 2: Configure Environment Variables

Create a `.env` file in the project root:

```ini
# Server Port
PORT=8080

# Google Gemini API Key (Optional: system seamlessly falls back to deterministic rule-based advisory if omitted)
GEMINI_API_KEY=your_gemini_api_key_here
GEMINI_MODEL=gemini-1.5-flash

# SerpApi Key (Optional: system provides rich mock rental data if omitted)
SERPAPI_API_KEY=your_serpapi_key_here

# Database Configuration (Defaults to embedded H2 in PostgreSQL mode; no external database required)
DATABASE_URL=jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL
DATABASE_USERNAME=sa
DATABASE_PASSWORD=

# CORS Allowed Origins
CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:5173,http://localhost:4173

# Frontend API Target
VITE_API_BASE_URL=http://localhost:8080
```

> [!NOTE]
> **Zero-Setup Development Mode**: Neither `GEMINI_API_KEY` nor `SERPAPI_API_KEY` is mandatory to run and evaluate RentFair 2.0. If `GEMINI_API_KEY` is not provided, the platform automatically activates its built-in `RuleBasedFinancialAdvisorService`. If `SERPAPI_API_KEY` is not provided, the platform automatically serves realistic curated rental listings across Bangalore localities.

---

### Step 3: Build & Start the Backend

Open a terminal in the project root:

```bash
cd backend

# On Windows (PowerShell / Command Prompt):
.\mvnw.cmd spring-boot:run

# On Linux / macOS:
./mvnw spring-boot:run
```

The Spring Boot backend will start on `http://localhost:8080`.  
Verify health by navigating to `http://localhost:8080/api/health`.

---

### Step 4: Build & Start the Frontend

Open a second terminal in the project root:

```bash
# Install frontend dependencies
npm install

# Start Vite development server
npm run dev
```

The Vite dev server will start on `http://localhost:5173`. Open this URL in your web browser.

---

## Environment Variables Reference

| Variable | Default Value | Required? | Description |
| :--- | :--- | :--- | :--- |
| `PORT` | `8080` | No | HTTP server port for Spring Boot. |
| `GEMINI_API_KEY` | *(empty)* | Optional | Google Gemini API key. If absent, fallback advisor engages automatically. |
| `GEMINI_MODEL` | `gemini-1.5-flash` | No | Gemini model name. |
| `SERPAPI_API_KEY` | *(empty)* | Optional | SerpApi key for real-time web rental scraping. |
| `DATABASE_URL` | `jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL` | No | JDBC connection string. Defaults to zero-Docker in-memory H2. |
| `DATABASE_USERNAME` | `sa` | No | Database username. |
| `DATABASE_PASSWORD` | *(empty)* | No | Database password. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173,http://localhost:4173` | No | Comma-delimited list of permitted CORS origins. |
| `VITE_API_BASE_URL` | `http://localhost:8080` | No | API base URL consumed by Vite client. |

---

## Database & Schema Migrations

RentFair utilizes **Flyway** for database schema versioning. Migrations execute automatically upon application startup from `backend/src/main/resources/db/migration/`:

1. `V1__initial_schema.sql`: Creates core `rental_listings` and `market_baselines` tables with primary keys, constraints, and audit timestamps.
2. `V2__add_provenance_and_extraction_columns.sql`: Adds metadata columns for provenance tracking, confidence scoring, and unstructured text parsing.
3. `V3__add_query_indexes.sql`: Adds multi-column composite indexes covering `(locality, bhk, rent_amount)` to accelerate sub-millisecond filtering.

### Running with PostgreSQL (Production)
To connect to an external PostgreSQL instance, update your `.env` or system environment variables:
```ini
DATABASE_URL=jdbc:postgresql://localhost:5432/rentfair_db
DATABASE_USERNAME=postgres
DATABASE_PASSWORD=your_password
DATABASE_DRIVER=org.postgresql.Driver
```

---

## Testing & Verification

RentFair 2.0 has been rigorously validated across automated backend and frontend test suites:

### Backend Test Suite (182 Tests)
Run all backend tests:
```bash
cd backend
.\mvnw.cmd test
```
- **182 Tests Passed | 0 Failures | 0 Errors | 0 Skipped**
- **Coverage**:
  - `BudgetCalculationServiceTest`: 50/30/20 budget calculations, tier breakdowns, zero income boundaries.
  - `AffordabilityCalculationServiceTest`: Cash-flow burden, move-in capital drain, multi-property ranking.
  - `HousingStressTestServiceTest`: Income shock (-15%), rent escalation (+10%), utility inflation (+20%), compound crises.
  - `AiFinancialAdvisorServiceTest`: Grounded prompt composition, calculation reference verification, zero-arithmetic validation.
  - `FairnessEngineServiceTest`: Tukey IQR outlier fences, 4-tier comparable cascade, strict target exclusion.
  - `RateLimitServiceTest`: Bucket4j token bucket rate limiting across Tier 1–5 endpoints.

### Frontend Test Suite (51 Tests across 7 Suites)
Run frontend verification suites:
```bash
npx tsx tests/stage2Verification.test.ts
npx tsx tests/stage3Verification.test.ts
npx tsx tests/stage4Verification.test.ts
npx tsx tests/stage5Verification.test.ts
npx tsx tests/benchmarkConsistencyVerification.test.ts
npx tsx tests/fairnessColorVerification.test.ts
npx tsx tests/fairnessDisplay.test.ts
```
- **51 Tests Passed | 0 Failures**
- **Coverage**:
  - Financial type contracts & DTO serialization.
  - Budget calculations and stress test UI state mapping.
  - AI Advisor Q&A and diagnosis panel rendering.
  - Single-benchmark consistency between rental cards, modals, and comparison tables.
  - WCAG-compliant color contrast for fairness and financial status badges.

---

## Statistical Methodology & Transparency Disclosures

### 1. Tukey's Interquartile Range (IQR) Outlier Fencing
Rather than using arbitrary thresholds, RentFair calculates quartile boundaries across comparable listing sets:
$$\text{IQR} = Q_3 - Q_1$$
$$\text{Lower Typical Bound} = \max(0, Q_1 - 1.5 \times \text{IQR})$$
$$\text{Upper Typical Bound} = Q_3 + 1.5 \times \text{IQR}$$

- Listings outside the typical bounds are classified as statistical outliers (`SIGNIFICANTLY_BELOW_TYPICAL` or `SIGNIFICANTLY_ABOVE_TYPICAL`).
- Outlier detection requires sample sufficiency ($N \ge 3$) with non-zero IQR.

### 2. Comparable Cluster Benchmark Consistency
To prevent benchmark collisions:
- Every displayed percentage variance and rupee difference is calculated against the **exact comparable-cluster median** (`comparableMedianRent`) of the listing's matched tier.
- Page-level locality averages are displayed strictly as contextual references and are never conflated with listing-specific fairness calculations.

### 3. Demo Data Transparency
- Live searches scrape current real estate listings via SerpApi.
- If SerpApi is unconfigured or exhausts its quota, RentFair transparently serves pre-seeded, realistic market baseline data across popular Bangalore micro-markets (Whitefield, Indiranagar, Koramangala, Bellandur, HSR Layout).
- All AI responses explicitly report their generation provenance (`GEMINI_AI` vs `RULE_BASED_FALLBACK`).

---

## Project Directory Structure

```
RentFair/
├── backend/                               # Spring Boot 3.3.4 Backend
│   ├── src/main/java/com/rentfair/
│   │   ├── ai/                            # Gemini LLM Provider & DTOs
│   │   │   ├── dto/                       # LlmCompletionRequest, LlmCompletionResponse
│   │   │   └── provider/                  # GeminiLlmProvider, LlmProvider interface
│   │   ├── config/                        # GeminiProperties, SerpApiProperties, CacheConfig
│   │   ├── controller/                    # REST API Controllers (Affordability, Budget, Advisor, Search)
│   │   ├── dto/                           # Data Transfer Objects
│   │   │   └── finance/                   # HousingBudget, Affordability, StressTest, Advisor DTOs
│   │   ├── model/                         # JPA Entities (RentalListing, MarketBaseline)
│   │   ├── ratelimit/                     # Bucket4j Token Bucket & Client IP Resolvers
│   │   ├── repository/                    # Spring Data Repositories
│   │   └── service/                       # Business Logic (Budget, Affordability, StressTest, AI, Fairness)
│   ├── src/main/resources/
│   │   ├── application.properties         # Backend configuration & defaults
│   │   └── db/migration/                  # Flyway SQL migrations (V1, V2, V3)
│   └── pom.xml                            # Maven dependencies & build setup
├── src/                                   # React 18 + TypeScript Frontend
│   ├── components/
│   │   ├── common/                        # Buttons, Badges, Modals, StatCards
│   │   ├── compare/                       # Multi-property comparison tables
│   │   ├── finance/                       # AI Financial Advisor, Stress Test Dashboard, Budget Planners
│   │   ├── listings/                      # RentalCard, ListingModal, FilterBar
│   │   └── search/                        # Search input, locality autocomplete
│   ├── data/                              # Curated fallback listings & market baselines
│   ├── pages/                             # Overview, HousingBudget, RentalAffordability, AiAdvisor, Compare
│   ├── services/                          # API client integrations
│   ├── types/                             # TypeScript interfaces & DTO contracts
│   └── App.tsx                            # Primary application shell & navigation
├── tests/                                 # Automated TypeScript test suites
├── public/                                # Static web assets & favicon
├── package.json                           # Frontend scripts & dependencies
├── vite.config.ts                         # Vite configuration & development proxy
└── README.md                              # Project documentation
```

---

## Arthaton 2026 Submission Note & Disclaimer

RentFair 2.0 was designed and engineered specifically for **Arthaton 2026** under the **AI for Finance** theme.

**Financial Disclaimer**: RentFair 2.0 provides automated financial decision intelligence and educational budget models based on user-supplied numbers and public market estimates. It does not constitute formal, accredited financial, legal, or investment advice. Tenants should review formal lease agreements with licensed legal and financial professionals.
