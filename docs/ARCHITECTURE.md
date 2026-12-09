# RentFair Architecture

RentFair 2.0 is structured as a decoupled **React 18 + TypeScript** single-page application (`src/`) backed by a **Java 21 + Spring Boot 3.3.4** REST API (`backend/`).

---

## 1. Frontend / Backend Separation

- **Frontend (`src/`):** Owns UI rendering, client-side input validation (`affordabilityState.ts`, `advisorState.ts`, `marketCompareValidation.ts`), in-memory cross-page session state (`App.tsx`, `financialSync.ts`), URL tab routing (`routing.ts`), and request cancellation (`requestLifecycle.ts`). It never stores external API keys or computes authoritative financial metrics.
- **Backend (`backend/src/main/java/com/rentfair/`):** Owns all deterministic `BigDecimal` financial calculations, Tukey IQR rental benchmarking, SerpApi ingestion, Google Gemini orchestration, rule-based advisory fallback, per-IP rate limiting, Caffeine caching, and Flyway-managed persistence.

```mermaid
flowchart LR
    Browser["React SPA (src/App.tsx)"] -->|"/api/* via Vite proxy (dev) or same-origin"| Filter["CORS + Bucket4j RateLimitingFilter"]
    Filter --> Ctrl["@RestController Endpoints"]

    Ctrl --> Search["RentalSearchService &\nMarketComparisonService"]
    Ctrl --> Finance["BudgetCalculationService\nAffordabilityCalculationService\nHousingStressTestService"]
    Ctrl --> Advisor["AiFinancialAdvisorService"]

    Search --> Serp["SerpApiClient\n(+ Outbound Bucket4j)"]
    Search --> Fairness["FairnessEngineService\n(4-Tier Clustering + Tukey IQR)"]
    Search --> DB[("PostgreSQL / H2\nFlyway V1–V3")]

    Advisor --> Finance
    Advisor -->|"Grounded Math + Sanitized Text"| Gemini["GeminiLlmProvider"]
    Advisor -.->|"Missing Key / Timeout / Error"| Fallback["RuleBasedFinancialAdvisorService"]
```

---

## 2. Request and Response Flow

1. **Client Dispatch (`src/utils/apiClient.ts`):**
   - `resolveApiBaseUrl` targets `http://localhost:8080` in Vite dev mode (or `VITE_API_BASE_URL` when set) and `""` (same-origin) in unified production builds.
   - Every service call passes an `AbortSignal` from `createRequestGuard()` so superseded requests or unmounted views cancel cleanly.
   - `requestJson` verifies JSON `Content-Type` headers, catches HTML SPA fallback responses (`ApiConnectionError`), parses HTTP `429` `Retry-After` headers (`ApiRateLimitError`), and preserves backend `message` + `details[]` (`ApiHttpError`).
2. **Backend Processing:**
   - `RateLimitingFilter` enforces per-IP Bucket4j token buckets (`search`, `comparison`, `database`, `health`, `ai-advisor`, `finance`).
   - Controllers validate request DTOs using Jakarta Bean Validation (`@Valid`) and delegate to stateless Spring services.
   - `GlobalExceptionHandler` maps validation, network, rate-limit, and unexpected errors into structured `ApiErrorResponse` JSON payloads without leaking stack traces.

---

## 3. Cross-Page Financial Session Synchronization

`App.tsx` owns the single in-memory session state (`financialSession`, `advisorSession`, `affordabilitySession`, `marketCompareSession`), coordinated by pure transition functions in `src/utils/financialSync.ts`:

```mermaid
flowchart TD
    HB["HousingBudgetPage\n(form + itemized expenses)"] -->|"applyBudgetFormChange"| FS["App.tsx financialSession\n(budgetForm, budgetResult, userProfile)"]
    RA["RentalAffordabilityPage\n(userProfile)"] -->|"applyUserProfileChange"| FS
    AA["AiAdvisorPage\n(userProfile)"] -->|"applyUserProfileChange"| FS

    FS -->|"deriveUserProfileFromBudget\n(sum defined itemized -> nonHousingLivingExpenses)"| RA
    FS -->|"reconcileAdvisorSessionForContext"| AA
    FS -->|"invalidateAffordabilityResults\n(clears results & errors)"| RA
```

- **Itemized vs. Aggregate Living Expenses:**
  - Updating any of the 5 itemized fields in Housing Budget (`foodExpenses`, `transportationExpenses`, `utilityExpenses`, `debtObligations`, `otherExpenses`) computes their sum into `userProfile.nonHousingLivingExpenses` (or `undefined` if all 5 are omitted).
  - Editing aggregate `nonHousingLivingExpenses` in Rental Affordability or AI Advisor updates `userProfile.nonHousingLivingExpenses` **without fabricating or overwriting** itemized Housing Budget fields.
- **No `localStorage` Financial Persistence:** Fresh browser loads always start with empty financial forms (`EMPTY_BUDGET_REQUEST`, `EMPTY_USER_PROFILE`). Only saved watchlist listings and favorite localities use `localStorage`.
- **No Nested State Updaters:** `App.tsx` reads `financialSessionRef.current` synchronously inside handlers and dispatches `setFinancialSession`, `setAdvisorSession`, and `setAffordabilitySession` as sibling state updates.

---

## 4. Deterministic Financial Calculations

- **Housing Budget (`BudgetCalculationService`):** Uses `BigDecimal` (`RoundingMode.HALF_UP`) to compute `recommendedHousingBudget` from net monthly income, itemized commitments, savings target, and `customHousingRatioPercentage` (`10%–60%`), along with `25%`, `30%`, `35%`, and custom budget tiers and emergency runway.
- **Rental Affordability (`AffordabilityCalculationService`):**
  - Evaluates monthly housing outflow (`rent + maintenance + utilities + commute + other`) and Day-1 move-in capital drain.
  - Blank `securityDeposit` defaults to `3 × monthlyRent`; explicit `0` is preserved as `₹0`.
  - Omitted `currentSavings` returns `null` for `currentLiquidSavings`, `remainingSavingsAfterMoveIn`, `moveInDrainPercentage`, and `postMoveInEmergencyRunwayMonths`, rendered as `Unavailable` on the frontend.
  - Multi-property comparison preserves submission order, assigns deterministic `prop-<i+1>` fallback IDs when blank, and matches `bestChoicePropertyId` by trimmed ID (with aligned-index fallback only when IDs are blank and array lengths match).
- **Market Fairness (`FairnessEngineService`, `MarketBaselineService`, `MarketComparisonService`):**
  - Excludes the target listing from its own peer cluster, applies a 4-tier comparable cascade, and computes median rent, Q1, Q3, IQR, and Tukey `1.5 × IQR` outlier bounds.
  - `MarketComparisonService` returns `null` comparison spread metrics when fewer than 2 localities have sufficient priced samples.

---

## 5. AI Advisor Integration & Deterministic Fallback

1. **Grounding First:** `AiFinancialAdvisorService` always calls `AffordabilityCalculationService` and `HousingStressTestService` first to build `AdvisorCalculationReferencesDto`.
2. **Sanitization:** Untrusted strings (property title, locality, focus area, user question) are stripped of control characters, checked against prompt-injection patterns, and wrapped in XML data tags (`<untrusted_property_metadata>`, `<untrusted_user_focus>`, `<user_financial_question>`).
3. **LLM + Failover:** `GeminiLlmProvider` calls the Gemini REST endpoint (`gemini.timeout-seconds=15`) with bounded retries on transient failures. If `GEMINI_API_KEY` is missing, rate-limited, or fails, `RuleBasedFinancialAdvisorService` generates a deterministic response with `provenance: "RULE_BASED_FALLBACK"`.
4. **Independent Operation Settlement:** In `AiAdvisorPage.tsx`, diagnosis (`diagnoseHousing`) and stress testing (`executeStressTest`) settle via `Promise.allSettled` with independent error/retry banners so a failure in one does not discard valid results from the other.

---

## 6. Listing Handoff & Stale-Result Invalidation

- **One-Time Listing Piping:** Clicking `Affordability` or `AI Advisor` on a listing sets `affordabilityListing` or `advisorListing` in `App.tsx`. The target page applies the listing into its session state on mount/update and immediately calls `onClearPipedListing?.()` so navigating away and returning via the navbar never reapplies an old listing over newer edits.
- **Per-Result Advisor Fingerprints (`advisorState.ts` & `financialSync.ts`):**
  - `buildAdvisorContextFingerprint(property, userProfile)` canonically hashes property ID, locality, rent, all secondary property fees/deposits, income, living expenses, savings target, liquid savings, and `customHousingRatioPercentage`.
  - `AiAdvisorPage` and `AiAdvisorQna` capture `requestFingerprint` at dispatch and verify `requestFingerprint === latestFingerprint` (plus sequence/abort guards) before committing any async response.
  - Results store their own `diagnosisFingerprint`, `stressTestFingerprint`, and `qnaContextFingerprint`. When shared financial inputs change on any page, `reconcileAdvisorSessionForContext` clears only the stale results without ever rebinding old advice to a new fingerprint.
- **Loading Flag Hygiene:** All loading booleans (`isCalculating`, `isEvaluatingSingle`, `isEvaluatingComparison`, `isLoadingDiagnosis`, `isLoadingStress`, `isSubmitting`, `isLoading`) stay local to the mounted component. Unmounting aborts in-flight requests, and `AiAdvisorQna` strips incomplete `isLoading` entries on unmount so returning to a tab never leaves a stuck spinner.
