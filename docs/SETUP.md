# RentFair Local Setup & Build Guide

---

## 1. Prerequisites

- **Java Development Kit (JDK):** 21 or newer
- **Apache Maven:** 3.9+ (`mvn` on `PATH`)
- **Node.js & npm:** Node 22.6+ (required for native TypeScript execution in `node --test`)
- **PostgreSQL:** Optional (local development defaults to embedded H2 in `MODE=PostgreSQL`)

---

## 2. Environment Configuration

From the repository root:

```bash
cp .env.example .env
```

On Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Never commit `.env` or real API credentials. Optional Spring overrides can also be placed in `backend/src/main/resources/application-local.properties` (see `backend/src/main/resources/application-example.properties`).

### Environment Variables

| Variable | Default | Purpose |
| :--- | :--- | :--- |
| `PORT` | `8080` | Backend HTTP port. |
| `SERPAPI_API_KEY` | *(empty)* | SerpApi key for live `/api/rentals/search` and `/api/v1/market-comparison`. Frontend Demo Dataset mode works without it. |
| `GEMINI_API_KEY` | *(empty)* | Google Gemini API key for AI Advisor narration. When omitted or unavailable, `RuleBasedFinancialAdvisorService` responds automatically. |
| `GEMINI_MODEL` | `gemini-3.5-flash` | Gemini model name used by `GeminiLlmProvider`. |
| `GEMINI_BASE_URL` | `https://generativelanguage.googleapis.com/v1beta/models` | Base URL for Gemini REST requests. |
| `DATABASE_URL` | `jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL` | JDBC or `postgres://` database URL. |
| `DATABASE_USERNAME` | `sa` | Database username. |
| `DATABASE_PASSWORD` | *(empty)* | Database password. |
| `DATABASE_DRIVER` | `org.h2.Driver` | JDBC driver (`org.postgresql.Driver` for JDBC PostgreSQL URLs). |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173,http://localhost:4173` | Comma-separated allowed browser origins. |
| `VITE_API_BASE_URL` | `http://localhost:8080` (dev) / `""` (prod) | Backend API base URL used by Vite/React. |

---

## 3. Database Configuration

- **Zero-Config Local Default (H2):** Out of the box, Spring Boot starts an in-memory H2 database in PostgreSQL compatibility mode (`MODE=PostgreSQL`) and applies Flyway migrations (`V1`–`V3`) automatically.
- **PostgreSQL:** Set `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, and `DATABASE_DRIVER=org.postgresql.Driver` in `.env` (note: `DatabaseConfig` also converts cloud `postgres://` / `postgresql://` URIs automatically).

---

## 4. Backend Setup (`http://localhost:8080`)

From the repository root:

```bash
mvn -f backend/pom.xml spring-boot:run
```

Verify backend health once started:

- Liveness: `GET http://localhost:8080/api/health/liveness`
- Readiness (checks DB): `GET http://localhost:8080/api/health/readiness`
- Comprehensive status (includes `serpApi.configured`): `GET http://localhost:8080/api/health`

---

## 5. Frontend Setup (`http://localhost:3000`)

In a second terminal from the repository root:

```bash
npm install
npm run dev
```

On Windows PowerShell (if `npm.ps1` is blocked by execution policy):

```powershell
npm.cmd install
npm.cmd run dev
```

`vite.config.ts` binds port `3000` (falling back to `3001` if `3000` is busy) and proxies `/api` and `/health` to `http://localhost:8080`.

---

## 6. Running Tests

### Frontend Offline Unit & Verification Suites
```bash
npm test
```
*(Runs `node --test tests/*.test.ts`; no running backend required.)*

### Frontend TypeScript Check
```bash
./node_modules/.bin/tsc --noEmit
```
On Windows PowerShell:
```powershell
.\node_modules\.bin\tsc.cmd --noEmit
```

### Live Frontend-to-Backend Integration Tests
Requires Spring Boot backend running on `http://localhost:8080`:
```bash
npm run test:e2e
```

### Backend Tests (JUnit 5 + Mockito)
```bash
mvn -f backend/pom.xml test
```

---

## 7. Production Build

### Standalone Frontend Bundle (`dist/`)
```bash
npm run build
```
*(Executes `tsc && vite build`.)*

### Unified Spring Boot Static Build + JAR
```bash
npm run build:static
mvn -f backend/pom.xml clean package
```

### Docker
```bash
docker compose up --build
```

---

## 8. Common Setup Problems

- **CORS error when Vite starts on port `3001` instead of `3000`:** Ensure `http://localhost:3001` is included in `CORS_ALLOWED_ORIGINS` in `.env` and restart the Spring Boot backend.
- **PowerShell `npm.ps1` execution policy error:** Run `npm.cmd` (e.g., `npm.cmd test`, `npm.cmd run dev`, `npm.cmd run build`) and `.\node_modules\.bin\tsc.cmd --noEmit`.
- **`SERPAPI_API_KEY` missing or quota exhausted:** Live search returns an explicit error banner; click **Explore Demo Dataset** for offline walkthroughs without consuming SerpApi credits.
- **`GEMINI_API_KEY` missing or rate-limited:** AI Advisor switches automatically to `RuleBasedFinancialAdvisorService` (`RULE_BASED_FALLBACK` provenance badge) while keeping all deterministic calculations intact.
- **Node `< 22.6` error on `.ts` test files:** Upgrade to Node 22.6+ so `node --test tests/*.test.ts` can execute TypeScript test files natively.
