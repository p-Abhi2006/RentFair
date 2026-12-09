# RentFair 2.0 — Java Spring Boot Backend

Backend API for **RentFair 2.0**, powered by Java 21, Spring Boot 3.3.4, deterministic `BigDecimal` financial engines, Tukey IQR statistical benchmarking, live SerpApi rental aggregation, Google Gemini narrative advisory with rule-based failover, PostgreSQL + Flyway migrations, and Bucket4j rate limiting.

For full-stack setup, screenshots, and honest limitations, see the root [README.md](../README.md).

---

## 1. Tech Stack & Architecture

- **Java & Framework:** Java 21 LTS, Spring Boot 3.3.4 (`RestClient`, Spring Data JPA, Jakarta Bean Validation, Spring Cache)
- **Financial & Statistical Core:** Deterministic Java `BigDecimal` (`RoundingMode.HALF_UP`) budget, affordability, and 4-scenario stress-test engines; 4-tier comparable clustering with Median and Tukey `1.5 × IQR` outlier detection
- **AI Integration:** Google Gemini API (`gemini-3.5-flash` via `GeminiLlmProvider`, bounded `1s`/`2s` retry on transient errors, resilient JSON parsing) with automatic failover to `RuleBasedFinancialAdvisorService` (`OpenAiLlmProvider` is a non-active stub)
- **Database & Migrations:** PostgreSQL in production (`DatabaseConfig` auto-converts `postgres://` and `postgresql://` URIs) + embedded H2 (`MODE=PostgreSQL`) for zero-Docker local development, governed by Flyway (`V1`–`V3`) and `ddl-auto=validate`
- **External Rental Source:** SerpApi Google Search (`https://serpapi.com/search`) protected by an application-wide outbound Bucket4j limiter
- **Ingress Rate Limiting:** Per-IP Bucket4j token buckets backed by bounded Caffeine caches (`RateLimitingFilter` + `ClientIpResolver`)
- **Caching:** Spring `ConcurrentMapCacheManager` (`rentalSearches` cached in memory; `marketBaselines` declared)

### Package Structure

```text
com.rentfair/
├── RentFairApplication.java    # Spring Boot entrypoint + .env loader (dotenv-java)
├── ai/                         # LlmProvider, GeminiLlmProvider, OpenAiLlmProvider (stub), AI DTOs
├── client/                     # SerpApiClient (outbound Bucket4j limiter) & SerpApi DTOs
├── config/                     # AppConfig (RestClient, CORS, Cache), DatabaseConfig, Gemini/SerpApi/RateLimit properties, SpaWebMvcConfig
├── controller/                 # RentalSearch, MarketBaseline, MarketComparison, Budget, Affordability, AiFinancialAdvisor, Health
├── dto/                        # Rental/market DTOs, ApiErrorResponse, and finance/* contracts
├── exception/                  # GlobalExceptionHandler & typed domain exceptions
├── model/                      # JPA entities: RentalListingEntity, SearchQueryEntity
├── ratelimit/                  # RateLimitingFilter, RateLimitService, RateLimitRegistry, RateLimitTier, ClientIpResolver
├── repository/                 # RentalListingRepository, SearchQueryRepository
├── service/                    # FairnessEngine, Market*, BudgetCalculation, AffordabilityCalculation, HousingStressTest, AiFinancialAdvisor, RuleBasedFinancialAdvisor, RentalSearch
└── util/                       # RentalQueryBuilder, SerpApiResultParser
```

---

## 2. Database & Flyway Migrations

Migrations reside under `src/main/resources/db/migration/`:
- `V1__initial_schema.sql` — Creates `search_queries` and `rental_listings` tables
- `V2__add_provenance_and_extraction_columns.sql` — Adds `retrieval_timestamp`, `extraction_status`, and boolean provenance flags
- `V3__add_query_indexes.sql` — Adds indexes for `search_queries` and `rental_listings`

Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate` so the schema stays strictly aligned with Flyway scripts.

---

## 3. Environment Variables & Configuration

Configuration binds from environment variables or a local `.env` file via `dotenv-java` (see [`backend/.env.example`](.env.example) and [`src/main/resources/application-example.properties`](src/main/resources/application-example.properties)). Never commit real secrets.

| Variable | Required | Default | Description |
|---|---|---|---|
| `GEMINI_API_KEY` | Optional | *(empty)* | Google Gemini API key. If omitted/invalid/unavailable, `AiFinancialAdvisorService` automatically fails over to `RuleBasedFinancialAdvisorService` |
| `GEMINI_MODEL` | Optional | `gemini-3.5-flash` | Gemini model ID |
| `GEMINI_BASE_URL` | Optional | `https://generativelanguage.googleapis.com/v1beta/models` | Base endpoint URL for Gemini REST calls |
| `SERPAPI_API_KEY` | **Yes** (for live search) | *(empty)* | SerpApi API key required for live `/api/rentals/search` and `/api/v1/market-comparison` |
| `DATABASE_URL` | Optional | `jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL` | JDBC or `postgres://` URI |
| `DATABASE_USERNAME` | Optional | `sa` | Database username |
| `DATABASE_PASSWORD` | Optional | *(empty)* | Database password |
| `DATABASE_DRIVER` | Optional | `org.h2.Driver` | JDBC driver (`org.postgresql.Driver` when using JDBC PostgreSQL URLs) |
| `PORT` | Optional | `8080` | HTTP server port |
| `CORS_ALLOWED_ORIGINS` | Optional | `http://localhost:3000,http://localhost:5173,http://localhost:4173` | Comma-separated allowed browser origins |

---

## 4. Running & Testing the Backend

From the `backend/` directory (or using `mvn -f backend/pom.xml ...` from the repo root):

```bash
# Run full unit & Spring integration test suite
mvn test

# Package unified jar
mvn clean test package

# Launch the development server on http://localhost:8080
mvn spring-boot:run
```

---

## 5. REST API Specification

### Rental Search & Market Intelligence
- `GET /api/rentals/search` (alias: `/api/v1/rentals`) — Live SerpApi search, snippet extraction, and Tukey IQR fairness scoring (`location`/`locality`, `bhk`, `propertyType`, `minRent`, `maxRent`, `minArea`, `maxArea`, `furnishing`, `sortBy`)
- `GET /api/v1/rentals/{id}` — Persisted listing detail lookup
- `GET /api/v1/rentals/compare?ids=id1,id2` — Multi-listing detail lookup from persistence
- `GET /api/v1/market-baseline` (alias: `/api/market-baseline`) — Aggregated statistical baseline (`locality`/`location`, `bhk`)
- `GET` / `POST /api/v1/market-comparison` (aliases: `/api/market-comparison`) — Cross-locality market comparison (consumes 1 Bucket4j token per locality)

### Financial Planning & AI Advisor
- `POST /api/v1/finance/budget/calculate` (aliases: `/api/v1/finance/budget`, `/api/v2/finance/budget*`) — Deterministic smart housing budget ceiling and tier breakdown
- `POST /api/v1/finance/affordability/evaluate` (aliases: `/api/v1/finance/affordability`, `/api/v2/finance/affordability*`) — Single-property monthly cash-flow & upfront move-in capital drain analysis
- `POST /api/v1/finance/affordability/compare` (alias: `/api/v2/finance/affordability/compare`) — Up to 4 candidate properties ranked for affordability
- `POST /api/v1/finance/stress-test` (aliases: `/api/v1/finance/advisor/stress-test`, `/api/v2/finance/stress-test`) — 4-scenario deterministic financial stress simulation (`-15%` income, `+10%` rent, `+20%` utilities/commute, compound crisis, plus custom percentages)
- `POST /api/v1/finance/advisor/diagnose` (alias: `/api/v2/finance/advisor/diagnose`) — Grounded lease diagnosis (`GEMINI_AI` or `RULE_BASED_FALLBACK` provenance)
- `POST /api/v1/finance/advisor/ask` (alias: `/api/v2/finance/advisor/ask`) — Prompt-sanitized natural-language tenant financial Q&A

### Health Probes
- `GET /api/health` (aliases: `/api/v1/health`, `/health`) — Aggregate health including SerpApi configuration boolean and DB check
- `GET /api/health/liveness` (aliases: `/api/v1/health/liveness`, `/health/liveness`) — Dependency-free liveness probe
- `GET /api/health/readiness` (aliases: `/api/v1/health/readiness`, `/health/readiness`) — Database connectivity readiness probe
