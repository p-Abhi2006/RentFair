# RentFair Testing & Verification Report

This document records the verified automated checks and live browser smoke-test results following post-hackathon engineering hardening (Phases 2C-A through 2C-F).

---

## 1. Automated Verification Results

| Check | Command | Result | Scope & Notes |
| :--- | :--- | :--- | :--- |
| **Frontend Test Suite** | `npm test` (`node --test tests/*.test.ts`) | **160 / 160 passed** (`46` suites, exit `0`) | Covers API client error/HTML fallback, routing, affordability validation & debounce guards, AI Advisor fingerprints & independent settlement, Market Compare validation, Overview view-state lifecycle, DTO nullability parity, and cross-page financial sync. |
| **TypeScript Typecheck** | `./node_modules/.bin/tsc --noEmit` | **Passed** (exit `0`) | Full strict TypeScript compilation check across `src/`. |
| **Production Build** | `npm run build` (`tsc && vite build`) | **Passed** (exit `0`) | Verified production bundle generation (`dist/`). |

*Note on backend tests:* Backend JUnit 5 + Mockito suites reside under `backend/src/test/java/com/rentfair/` (`mvn -f backend/pom.xml test`).

---

## 2. Live Browser Smoke Test Results (`http://localhost:3001` -> `http://localhost:8080`)

Executed against a running Spring Boot backend (`H2` PostgreSQL-compatibility mode) and Vite frontend with live SerpApi and Google Gemini integrations:

| Module / Journey | Status | Verified Behavior |
| :--- | :--- | :--- |
| **Explore Rentals** | **PASS (Live SerpApi)** | Searched `"Whitefield, Bangalore"` (`2 BHK`, max rent `₹80,000`). Returned **9** live listings under `Live SerpApi Data • Spring Boot Active` (`HTTP 200`). Missing area/deposit fields rendered cleanly without fabricated numbers. |
| **Rental Affordability** | **PASS (Live Backend)** | Piped a live `₹25,000/mo` listing. Blank deposit defaulted to `3×` rent estimate (`₹75,000`, `₹1,00,000` move-in cash); explicit `0` deposit stayed `₹0.00` (`₹25,000` move-in cash). Sample evaluation at `₹95,000/mo` returned `PROCEED WITH CAUTION`. |
| **Housing Budget** | **PASS (Live Backend)** | Synchronized `₹1,20,000` income, `₹20,000` savings goal, and `₹3,00,000` liquid savings from Affordability while leaving all 5 itemized expense fields blank. Computed `HEALTHY` (`₹36,000` recommended housing, `25%/30%/35%` tiers, `4.5 mo` runway) and preserved inputs/results across navigation to Overview and back. |
| **Market Compare** | **PASS (Live SerpApi)** | Compared `Whitefield` (`₹29,000/mo` median, `7` priced / `9` total, `Q1 ₹23,000`, `Q3 ₹42,512`, `IQR ₹19,512`, `Sufficient live data`) vs. `Indiranagar` (`₹35,000/mo` median, `2` priced / `9` total, `Q1 ₹20,000`, `Q3 ₹50,000`, `IQR ₹30,000`, `Limited sample`). |
| **AI Financial Advisor** | **PASS (Live Gemini)** | Executed Diagnosis (`GEMINI 3.5 FLASH LITE`, `Sound Financial Decision`), 4-Scenario Stress Test (`Highly Resilient`, `COMPOUND_CRISIS` `₹44,500` disposable, `5.2 mo` runway), and Q&A (`GEMINI 3.5 FLASH LITE`), all matching exact grounded metrics. |
| **Cross-Page Sync & Invalidation** | **PASS** | Navigating away and back preserved Advisor Q&A tab and answer; changing income in Housing Budget synced the new income to Advisor and Affordability and invalidated stale Diagnosis, Stress, Q&A, and Affordability results. |
| **Listing Handoff & Replacement** | **PASS** | Piped a live listing into AI Advisor, switched to a sample property, navigated away and back (old piped listing was not reapplied), then piped a second live listing and verified clean replacement with no stuck loading spinners. |
| **Console & Network** | **PASS (with a11y hints)** | **0** browser console errors, **0** uncaught exceptions, and **0** failed (`4xx`/`5xx`) network requests during the smoke test. |

---

## 3. Explicit Limitations & Disclosures

- **Rule-Based AI Fallback Not Live-Triggered in Browser:** Because live Gemini (`GEMINI 3.5 FLASH LITE`) succeeded on both Diagnosis and Q&A during the browser smoke test, `RuleBasedFinancialAdvisorService` failover was **not** triggered in the live browser run; fallback behavior is verified via backend unit tests and source inspection.
- **Mounted React DOM Lifecycle Tests:** Frontend automated tests run under Node `node:test` without `jsdom` or `@testing-library/react`. Pure state/sync transitions and source-wiring assertions are automated, while React `useEffect` unmount/remount lifecycle behavior was verified via the live browser smoke test rather than mounted DOM unit tests.
- **Browser Accessibility Hints Observed:** Chrome DevTools reported non-error form accessibility issues (`No label associated with a form field`, `A form field element should have an id or name attribute`). These should not be treated as zero accessibility issues; a dedicated accessibility pass can address `htmlFor`/`id` bindings.

---

## 4. Hackathon Scope vs. Post-Hackathon Engineering Hardening

- **Hackathon Scope (SerpApi India Hackathon & Arthaton 2026):** Core Spring Boot backend (`BigDecimal` financial engines, Tukey IQR fairness clustering, SerpApi ingestion, Gemini + rule-based advisory, Flyway migrations) and React SPA modules.
- **Post-Hackathon Engineering Hardening (Phases 2C-A through 2C-F):**
  - Search recovery & budget-to-search navigation planning (`budgetNavigation.ts`).
  - Rental Affordability 300 ms debounce stale-result clearing & optional numeric validation (`affordabilityState.ts`).
  - AI Advisor independent `Promise.allSettled` diagnosis/stress error handling, custom stress retry preservation, persistent sub-tabs, and strict `monthlyRent > 0` readiness (`advisorState.ts`).
  - Market Compare input validation and Overview atomic search/baseline lifecycle (`marketCompareValidation.ts`, `overviewState.ts`).
  - Frontend/backend DTO nullability parity (`number | null` savings/runway/summary fields), strict Best Choice ID matching, and Housing Budget numeric/ratio bounds.
  - Cross-page financial session synchronization, per-result Advisor context fingerprints, and one-time piped listing consumption (`financialSync.ts`).
