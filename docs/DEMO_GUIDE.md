# RentFair 7–10 Minute Project Demonstration Guide

This walkthrough demonstrates RentFair end to end using temporary, non-sensitive sample inputs. Never enter real API keys or personal financial data on screen.

---

## Pre-Demo Checklist (30 Seconds)

1. Confirm backend is running on `http://localhost:8080` (`GET /api/health` returns `UP`).
2. Confirm frontend is running on `http://localhost:3000` (or `3001`).
3. Keep `Explore Demo Dataset` in mind as an instant offline fallback if live SerpApi quota is unavailable.

---

## 1. Introduce the Rental Fairness Problem (0:00 – 1:00)

- Open the **Overview** page (`/`).
- Frame the two core problems RentFair solves:
  1. **Price opacity:** Portal averages are skewed by outliers and omit context; RentFair uses **medians and Tukey IQR (`1.5 × IQR`) corridors**.
  2. **Cash-flow blind spots:** Advertised rent hides maintenance, utilities, commute, and Day-1 deposit drain; RentFair runs all money math deterministically in **Java `BigDecimal`** and uses **Google Gemini strictly to explain verified numbers** (with rule-based failover).

---

## 2. Explore Rentals — Live Market Discovery (1:00 – 2:30)

- Click **Explore Rentals** (`/explore`).
- Enter **`Whitefield, Bangalore`**, select **`2 BHK`**, keep Max Rent at **`₹80,000`**, and click **Analyze rental market**.
- Highlight:
  - Live listings with **0–100 Market Alignment** scores (`Near Typical`, `Above Typical`, `Below Typical`).
  - Honest missing-data handling (`Area not specified`, `₹/sqft unavailable`, omitted deposits) — RentFair never fabricates missing fields.

---

## 3. Market Compare — Cross-Locality Intelligence (2:30 – 3:45)

- Click **Market Compare** (`/market-compare`).
- Compare **`Whitefield`** and **`Indiranagar`** (`2 BHK`) and click **Run Market Comparison**.
- Highlight:
  - Median monthly rent spread, Q1/Q3/IQR ranges, and `₹/sqft` comparison.
  - Explicit sample sufficiency badges (`Sufficient live data` vs. `Limited sample`).

---

## 4. Housing Budget — Deterministic Planning (3:45 – 5:00)

- Click **Housing Budget** (`/budget`).
- Enter temporary inputs:
  - Net Monthly Income: **`120000`**
  - Food: **`12000`**, Commute: **`5000`**, Utilities: **`3000`**, Debt/EMIs: **`5000`**, Other: **`5000`** (`₹30,000` total)
  - Target Monthly Savings: **`20000`**, Liquid Bank Savings: **`300000`**
- Click **Calculate Smart Housing Budget**.
- Point out `Status: HEALTHY`, `₹36,000` balanced (`30%`) recommendation, `25%/30%/35%` tiers, and `4.5 mo` emergency runway.

---

## 5. Rental Affordability — Two-Dimensional Lease Check (5:00 – 6:30)

- Return to **Explore Rentals**, click **Affordability** on a live listing (e.g., a `₹25,000/mo` listing with no listed deposit).
- Notice:
  - The property details arrive pre-filled, and **income (`₹1,20,000/mo`), savings target (`₹20,000/mo`), and liquid savings (`₹3,00,000`) are already synchronized** from Housing Budget.
  - Leave Security Deposit blank and click **Evaluate Lease Affordability** to show the disclosed `3×` rent estimate (`₹75,000` deposit, `₹1,00,000` Day-1 move-in cash).
  - Enter **`0`** in Security Deposit and re-evaluate to show explicit zero is preserved (`₹25,000` Day-1 cash) rather than coerced to `3×`.

---

## 6. AI Financial Advisor — Diagnosis, Stress Test & Q&A (6:30 – 8:15)

- Click **Launch AI Advisor** (or pipe a listing from Explore Rentals into **AI Advisor**).
- Click **Generate AI Diagnosis & Stress Simulation**.
- Show all three tabs:
  1. **AI Financial Diagnosis:** Provenance badge (`GEMINI ...` or `RULE-BASED FALLBACK`), verdict, and narrative quoting the exact `BigDecimal` metrics (`₹120000` income, `₹25000` rent, `₹30000` living overhead).
  2. **Housing Stress Testing (4 Shocks):** `-15%` income, `+10%` rent, `+20%` inflation, and `COMPOUND_CRISIS`.
  3. **Interactive Q&A Engine:** Click a suggested prompt (e.g., *"Can I comfortably afford this property with my current savings?"*) to show grounded advice.
- *(Optional quick proof)* Switch to **Housing Budget**, change income to **`90000`**, and return to **AI Advisor** to show stale diagnosis/Q&A results are automatically invalidated instead of showing outdated `₹1,20,000` advice.

---

## 7. Architecture & Engineering Challenges (8:15 – 9:15)

- Briefly summarize the engineering safeguards built into RentFair:
  - **No AI math:** `BigDecimal` engines + Tukey IQR run in Java before Gemini is called; `RuleBasedFinancialAdvisorService` provides zero-downtime fallback.
  - **Async & state safety:** `AbortController` + sequence request guards + per-result context fingerprints prevent stale async responses or cross-page state drift.
  - **DTO nullability & validation parity:** Explicit `number | null` handling for missing savings/runway/market metrics and strict client/backend validation bounds.

---

## 8. Close with Key Technical Learnings (9:15 – 10:00)

- Separating deterministic financial computation from LLM narration makes AI features auditable and fallback-safe.
- Modeling missing vs. zero values explicitly (`undefined`/`null` vs. `0`) prevents silent financial distortions like phantom `3×` deposits or fabricated living expenses.
- Context-fingerprinted session state keeps multi-step workflows coherent across navigation without leaking stale advice.
