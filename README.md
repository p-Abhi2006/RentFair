# RentFair 2.0

A rental price fairness and tenant financial intelligence platform combining live SerpApi market aggregation, Tukey IQR statistical benchmarking, deterministic Java `BigDecimal` cash-flow analysis, and a grounded Google Gemini AI Financial Advisor with rule-based failover.

Originally built for the SerpApi India Hackathon and extended for Arthaton 2026 (AI for Finance), followed by post-hackathon engineering hardening across API resilience, DTO parity, cross-page session synchronization, and AI Advisor reliability.

---

## Problem Statement

Urban renters—particularly in fast-moving markets such as Bengaluru—face two disconnected blind spots before signing a lease:

1. **Rental Price Opacity:** Asking rents vary widely across fragmented portals, and raw averages are easily skewed by luxury outliers or incomplete listings.
2. **Cash-Flow & Liquidity Fragility:** Advertised monthly rent omits recurring commitments (maintenance, utilities, commute) and Day-1 capital drain (multi-month security deposits, brokerage fees, moving costs). Meanwhile, naive LLM-only calculators risk hallucinating financial ratios or inventing missing property data.

## Why RentFair Is Useful

- **Empirical Market Context:** Benchmarks asking rents against peer clusters using medians and Tukey Interquartile Range (`1.5 × IQR`) corridors without fabricating missing carpet area or deposit fields.
- **Zero AI Math Hallucinations:** All housing budgets, affordability ratios, move-in drain metrics, and 4-scenario stress tests are computed deterministically in Java `BigDecimal` (`RoundingMode.HALF_UP`) before any LLM prompt is constructed.
- **Resilient Advisory:** Google Gemini explains verified calculations and answers lease questions strictly within grounded numeric bounds, failing over automatically to a deterministic rule-based advisor when unavailable.

---

## Core Features

1. **Explore Rentals (`/explore`)**
   - Live Google Search rental ingestion via SerpApi (`GET /api/rentals/search`) paired with locality market baselines (`GET /api/v1/market-baseline`).
   - Preserves missing attributes (`null` deposit, missing carpet area) instead of fabricating charges, filters out invalid prices, and provides one-click handoff to Rental Affordability and AI Advisor, plus a curated **Demo Dataset** mode for offline walkthroughs.
2. **Market Compare (`/market-compare`)**
   - Side-by-side comparison of 2 to 5 localities (`POST /api/v1/market-comparison`) across BHK, property type, furnishing, and area filters.
   - Surfaces locality median rent, Q1/Q3/IQR spread, area-normalized `₹/sqft`, sample sufficiency indicators, and null-safe summaries when insufficient priced data is available.
3. **Housing Budget (`/budget`)**
   - Deterministic cash-flow planner (`POST /api/v1/finance/budget`) balancing net monthly income, 5 itemized living commitments (food, commute, utilities, debt/EMIs, other), savings targets, liquid savings, and a customizable housing ratio (`10%–60%`).
   - Outputs Conservative (`25%`), Balanced (`30%`), Stretched (`35%`), and Custom tiers, emergency runway months, and direct budget-to-search handoff.
4. **Rental Affordability (`/affordability`)**
   - Two-dimensional lease evaluator (`POST /api/v1/finance/affordability/evaluate` and `/compare` for up to 4 properties) separating **monthly recurring burden** from **Day-1 move-in capital drain**.
   - Defaults blank security deposits to a disclosed `3×` monthly rent estimate while preserving explicit `0` deposits, handles omitted savings (`null` runway -> `Unavailable`), and ranks multi-property comparisons deterministically.
5. **AI Financial Advisor (`/advisor`)**
   - Combines grounded **AI Financial Diagnosis** (`POST /api/v1/finance/advisor/diagnose`), **4-Scenario Stress Testing** (`-15%` income, `+10%` rent, `+20%` utility/commute inflation, and **Compound Crisis** plus custom shock sliders via `POST /api/v1/finance/stress-test`), and **Interactive Lease Q&A** (`POST /api/v1/finance/advisor/qna`).
   - Displays explicit provenance (`GEMINI_AI` vs. `RULE_BASED_FALLBACK`), validates readiness (`monthlyRent > 0`, `monthlyIncome > 0`), and invalidates stale results via context fingerprinting.

---

## How the Modules Work Together

```text
Explore Rentals ──(pipe listing once)──▶ Rental Affordability / AI Advisor
       │                                          ▲
       ▼                                          │ (shared financialSession:
Market Compare                             income, savings, target, ratio,
(2–5 localities)                           itemized sum -> living overhead)
                                                  │
Housing Budget ──(Apply maxRent to search)────────┴──▶ Overview / Explore
```

- **Shared Financial Session (`src/utils/financialSync.ts` + `src/App.tsx`):** Editing income, savings, savings targets, or custom housing ratios in Housing Budget, Rental Affordability, or AI Advisor updates the shared session in memory (with no `localStorage` persistence of financial figures). Itemized Housing Budget expenses sum into `nonHousingLivingExpenses`, while aggregate edits never fabricate itemized breakdowns.
- **Stale-Result Protection:** Changing shared financial inputs invalidates dependent `budgetResult`, `affordabilitySession` results/errors, and AI Advisor `diagnosis` / `stressTest` / `qnaHistory` whose captured context fingerprints no longer match.

---

## Technology Stack

- **Backend:** Java 21, Spring Boot 3.3.4 (Spring Web `RestClient`, Spring Data JPA, Jakarta Bean Validation, Spring Cache + Caffeine), Bucket4j 8.10.1, `dotenv-java`
- **Database & Migrations:** PostgreSQL (production), H2 in `MODE=PostgreSQL` (zero-Docker local dev), HikariCP, Flyway (`V1`–`V3`)
- **External Integrations:** SerpApi (Google Search engine) & Google Gemini API
- **Frontend:** React 18.3, TypeScript 5.6, Vite 6.0, Tailwind CSS 3.4, Lucide React
- **Testing & Packaging:** Node `node:test` (TypeScript unit & verification suites), JUnit 5 + Mockito, Docker (`Dockerfile`, `docker-compose.yml`), Vercel static config (`vercel.json`)

---

## Architecture Overview

RentFair separates presentation/session orchestration (React SPA) from all financial computation, external API calls, and persistence (Spring Boot API):

1. **Perimeter & Rate Limiting:** `AppConfig.corsFilter` + `RateLimitingFilter` (Bucket4j per-IP token buckets backed by Caffeine caches and `ClientIpResolver`).
2. **REST Controllers (`com.rentfair.controller.*`):** Validate payloads with `@Valid`, delegate to domain services, and return normalized `ApiErrorResponse` payloads via `GlobalExceptionHandler`.
3. **Deterministic Engines:** `BudgetCalculationService`, `AffordabilityCalculationService`, `HousingStressTestService`, `FairnessEngineService`, `MarketBaselineService`, and `MarketComparisonService`.
4. **AI & Search Gateways:** `AiFinancialAdvisorService` + `GeminiLlmProvider` + `RuleBasedFinancialAdvisorService`; `SerpApiClient` (with outbound Bucket4j limiter) + `SerpApiResultParser`.

For detailed diagrams, session state synchronization, and async race-condition guards, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## External Integrations

- **SerpApi:** Queries Google Search for live rental listings (`serpapi.base-url=https://serpapi.com/search`, 15s timeout, bounded by an outbound Bucket4j limiter). Unstructured snippets are parsed conservatively; missing attributes remain `null`.
- **Google Gemini:** Configured via `GEMINI_API_KEY` and `GEMINI_MODEL` (configured default `gemini-3.5-flash` in backend config; during live browser testing the UI badge displayed `GEMINI 3.5 FLASH LITE`). `GeminiLlmProvider` retries transient failures and falls back to `RuleBasedFinancialAdvisorService` on missing keys, timeouts, or rate limits.

---

## Financial Calculation Methodology

- **Precision:** All currency arithmetic uses Java `BigDecimal` with `RoundingMode.HALF_UP` (2 decimal places for monetary values, 1 decimal place for percentages and runway months).
- **Budgeting:** Balances a custom housing ratio ceiling (`10%–60%`, default `30%`) against cash flow after itemized living commitments and savings targets.
- **Affordability & Move-In Drain:** Evaluates recurring housing outflow (`rent + maintenance + utilities + commute + other`) alongside Day-1 cash (`deposit [or 3× rent if null] + first month rent + brokerage + moving costs`) and post-move emergency runway.
- **Fairness Benchmarking:** Excludes the target listing from its own peer cluster, cascades across 4 comparable matching tiers, and computes medians and Tukey IQR (`Q1 - 1.5 × IQR` to `Q3 + 1.5 × IQR`) corridors.

---

## Security and Reliability Considerations

- **No Frontend Secrets:** `SERPAPI_API_KEY` and `GEMINI_API_KEY` are never shipped to or referenced by the React client.
- **Prompt-Injection Guardrails:** `AiFinancialAdvisorService` strips control characters, filters known injection patterns, and wraps untrusted property titles, localities, focus text, and Q&A questions in passive XML tags (`<untrusted_property_metadata>`, `<untrusted_user_focus>`, `<user_financial_question>`).
- **Client API & Async Safety:** `src/utils/apiClient.ts` detects HTML SPA fallbacks on non-JSON responses, normalizes HTTP 429 `Retry-After` headers, and propagates `AbortError`. `createRequestGuard` and per-request context fingerprints prevent stale out-of-order responses from overwriting newer UI state.
- **No Sensitive Browser Storage:** Financial income, expenses, and savings live strictly in memory (`App.tsx`) and are never written to `localStorage`.

---

## Screenshots

| Smart Housing Budget Planner | Lease Affordability Analyzer | Financial Stress Test & AI Advisor |
| :---: | :---: | :---: |
| ![Housing Budget Planner](docs/screenshots/housing-budget.png) | ![Lease Affordability](docs/screenshots/lease-affordability.png) | ![AI Advisor & Stress Test](docs/screenshots/stress-test-advisor.png) |

---

## Local Setup Instructions

1. **Clone & create `.env`:**
   ```bash
   git clone https://github.com/p-Abhi2006/RentFair.git
   cd RentFair
   cp .env.example .env
   ```
2. **Start Backend (`http://localhost:8080`):**
   ```bash
   mvn -f backend/pom.xml spring-boot:run
   ```
3. **Start Frontend (`http://localhost:3000`):**
   ```bash
   npm install
   npm run dev
   ```
   *(On Windows PowerShell, use `npm.cmd install` and `npm.cmd run dev`.)*

For full prerequisites, PostgreSQL configuration, Docker notes, and troubleshooting, see [docs/SETUP.md](docs/SETUP.md) and [docs/DEMO_GUIDE.md](docs/DEMO_GUIDE.md).

---

## Environment Variable Documentation

| Variable | Default | Required | Purpose |
| :--- | :--- | :--- | :--- |
| `PORT` | `8080` | No | Backend HTTP server port. |
| `GEMINI_API_KEY` | *(empty)* | Optional | Enables live Google Gemini responses (falls back to rule-based advisor if omitted). |
| `GEMINI_MODEL` | `gemini-3.5-flash` | No | Gemini model identifier for `GeminiLlmProvider`. |
| `GEMINI_BASE_URL` | `https://generativelanguage.googleapis.com/v1beta/models` | No | Gemini REST endpoint base URL. |
| `SERPAPI_API_KEY` | *(empty)* | Optional* | Required for live search/market comparison (*UI Demo Dataset works without it). |
| `DATABASE_URL` | `jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL` | No | JDBC or `postgres://` URI (auto-normalized by `DatabaseConfig`). |
| `DATABASE_USERNAME` | `sa` | No | Database username. |
| `DATABASE_PASSWORD` | *(empty)* | No | Database password. |
| `DATABASE_DRIVER` | `org.h2.Driver` | No | JDBC driver (`org.postgresql.Driver` for PostgreSQL). |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173,http://localhost:4173` | No | Comma-separated allowed browser origins. |
| `VITE_API_BASE_URL` | `http://localhost:8080` (dev) / `""` (prod) | No | Backend base URL for the Vite client. |

---

## Testing and Verification

```bash
# Frontend automated tests (160/160 passing)
npm test

# TypeScript no-emit check & production Vite bundle
./node_modules/.bin/tsc --noEmit
npm run build

# Backend unit & integration tests
mvn -f backend/pom.xml test
```

See [docs/TESTING.md](docs/TESTING.md) for verified automated test results, live browser smoke-test evidence (including live SerpApi and Gemini 3.5 Flash Lite), and explicit testing limitations.

---

## Current Limitations

- **Snippet-Level Rental Parsing:** SerpApi organic search snippets sometimes omit carpet area or security deposit; RentFair preserves `null` rather than guessing values.
- **No User Authentication / Cloud Persistence:** Saved properties and favorite localities live in browser `localStorage`; tenant financial profiles are session-only in memory.
- **In-Memory Rate-Limit & Cache Scope:** Bucket4j rate limits and Caffeine caches (`15 min` search TTL, `30 min` baseline TTL) are per-instance rather than distributed across replicas.
- **Rule-Based Fallback Not Live-Tested in Browser:** Gemini succeeded during live browser verification (`GEMINI 3.5 FLASH LITE`), so the automatic rule-based fallback path was verified via unit tests and source inspection rather than triggered live.
- **Automated React DOM Lifecycle Coverage:** Frontend automated tests run under Node `node:test` without `jsdom`/`@testing-library/react`, so React `useEffect` unmount/remount behavior relies on live browser smoke testing rather than mounted DOM unit tests.

---

## Future Improvements

- Add `@testing-library/react` + `jsdom` (or Playwright CI) for automated mounted React lifecycle regression tests.
- Persist `comparableMedianRent` on `rental_listings` for single-record `/api/v1/rentals/{id}` lookups.
- Add Redis-backed distributed caching and rate limiting for multi-instance deployments.
- Explore hedonic/multivariate rent estimation alongside Tukey IQR benchmarks.

---

## Credits & License

- **Repository:** [p-Abhi2006/RentFair](https://github.com/p-Abhi2006/RentFair)
- **Origins:** Built for the SerpApi India Hackathon and extended for Arthaton 2026 (AI for Finance).
- **License:** See [LICENSE](LICENSE).
