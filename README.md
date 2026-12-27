<div align="center">
  <img src="upi-switch-springboot/src/main/resources/static/assets/akvora-logo-full.png" alt="AKVORA GROUP — Building a Better Tomorrow" width="420" />
  <h1>AKVORA · UPI-Style Payment Switch Simulator</h1>
  <p><strong>Real-time UPI payment switch built with Java 21, Spring Boot 3, Apache Kafka 3.9 (KRaft), and PostgreSQL 16.</strong></p>
  <p>
    <em>AKVORA GROUP · Building a Better Tomorrow</em>
  </p>
  <p>
    <img alt="Java 21" src="https://img.shields.io/badge/Java-21-06215A?style=flat-square&logo=openjdk&logoColor=white" />
    <img alt="Spring Boot 3.3.5" src="https://img.shields.io/badge/Spring%20Boot-3.3.5-06215A?style=flat-square&logo=springboot&logoColor=white" />
    <img alt="Apache Kafka 3.9" src="https://img.shields.io/badge/Kafka-3.9%20KRaft-C98A12?style=flat-square&logo=apachekafka&logoColor=white" />
    <img alt="PostgreSQL 16" src="https://img.shields.io/badge/PostgreSQL-16-06215A?style=flat-square&logo=postgresql&logoColor=white" />
    <img alt="Security Audited" src="https://img.shields.io/badge/Security-Hardened-047857?style=flat-square" />
  </p>
</div>

---

## Author & Brand Details

| Field | Detail |
|---|---|
| **Author** | **Akshay Kumar Satyala** |
| **Brand** | **AKVORA GROUP** — *Building a Better Tomorrow* |
| **Project** | Associate Software Engineer Resume Project #1 |
| **Stack** | Java 21 · Spring Boot 3.3.5 · Spring Data JPA · Apache Kafka 3.9 (KRaft) · PostgreSQL 16 |
| **Brand Palette** | Royal Midnight Navy (`#06215A`) · Burnished Gold (`#C98A12`) · Crisp Porcelain (`#F6F8FC`) |

> Add your public GitHub, LinkedIn, or portfolio email here before publishing this repository externally.

---

## Branded Live Dashboard (AKVORA Edition)

The web console at **http://localhost:8080** is styled directly around the **AKVORA GROUP** logo:
- **Logo Assets:** Custom header emblem (`akvora-mark.png`), full hero verdict logo (`akvora-logo-full.png`), and tab favicon (`akvora-favicon.png`).
- **Editorial Theme:** Porcelain background (`#F6F8FC`), pure white cards (`#FFFFFF`), Royal Midnight Navy (`#06215A`) primary actions, Burnished Gold (`#C98A12`) highlights & tapered spear divider, `Cinzel` wordmark, `Fraunces` display headings, `Plus Jakarta Sans` body, and `JetBrains Mono` tabular numerals — plus a toggleable Midnight Navy Dark Mode.
- **Interactive Workflows:**
  - Dynamic manifesto hero driven by live PostgreSQL settlement totals and DB ping latency (`dbLatencyMs`).
  - Animated **4-stage Live Switch Pipeline** (`Idempotent API` → `Kafka Event Bus` → `Bank Host Sim` → `Double-Entry Ledger`).
  - Clickable **Volume by Remitting Bank** bar chart (filters Payments by bank) & **Transaction Outcomes** SVG donut chart.
  - **`Ctrl+K` / `/`** quick search & command palette to jump to any view or UTR.
  - Slide-over **Transaction Inspector** drawer with lifecycle timeline, double-entry ledger postings, copy-UTR buttons, and inline reversal confirmation.
  - Status filter pills, safe CSV exports (formula-injection escaped), and live `DR = CR` double-entry balance indicator.

---

## Quick Start (Windows, No System Install Needed)

All runtimes are bundled **inside this folder** under `tools\` (Temurin JDK 21, Maven 3.9.9, PostgreSQL 16.6, Kafka 3.9.0). No admin rights or PATH changes required.

```powershell
powershell -ExecutionPolicy Bypass -File ".\start-all.ps1"
```

Then open **http://localhost:8080** (use `Ctrl+Shift+R` on first load if your browser cached an older UI).

| Service | Address | Notes |
|---|---|---|
| **Dashboard** | http://localhost:8080 | AKVORA branded UI, live polling, no login on localhost |
| **Health API** | http://localhost:8080/api/v1/health | Live PostgreSQL ping + `dbLatencyMs` + transaction count |
| **Actuator** | http://localhost:8080/actuator/health | Restricted (`show-details: when_authorized`) |
| **PostgreSQL** | `localhost:5433` / `upi_switch` | User `upi_admin` (env-configurable; local trust auth) |
| **Kafka** | `localhost:9092` | KRaft mode, 6 `upi.*` topics |

Helper scripts:
- `.\start-all.ps1` — starts PostgreSQL (waits for `pg_isready.exe` recovery), Kafka KRaft, and Spring Boot
- `.\status.ps1` — checks ports `5433`, `9092`, `8080` and health endpoint
- `.\test-api.ps1` — end-to-end smoke test (payment → Kafka → settlement → duplicate replay → retry → reconciliation → reversal)
- `.\reset-db.ps1` — restores the pristine 48-transaction seed dataset and restarts the app
- `.\stop-all.ps1` — gracefully stops Spring Boot, Kafka, and PostgreSQL

Alternative with Docker (if Docker Desktop is installed):
```bash
docker compose up --build
```

---

## What the Switch Actually Does

```text
POST /api/v1/payments/initiate
   │  idempotency + validation + content dedupe + VPA check + balance pre-check
   ├─> Kafka: upi.payment.requests
   │      └─ BankSimulatorListener (configurable failure rate / latency)
   │           └─> Kafka: upi.bank.responses
   │                  ├─ BANK_APPROVED  -> pessimistic row lock -> balance debit/credit -> ledger + statement -> SETTLED
   │                  ├─ BANK_TIMEOUT   -> RETRY_PENDING -> upi.payment.retries -> RetryScheduler (2s/4s/6s)
   │                  └─ BANK_DECLINED  -> FAILED
   └─> Kafka: upi.payment.events -> EventProjectionListener -> PostgreSQL transaction_events (audit trail)

POST /api/v1/payments/{utr}/reverse
   └─> Kafka: upi.reversal.requests -> ReversalListener -> pessimistic row lock -> compensating ledger + refund -> REVERSED

POST /api/v1/reconciliation/run
   └─ switch ledger DR entries vs bank statement DR entries
      -> MISSING_IN_BANK | AMOUNT_MISMATCH | STATUS_MISMATCH | MISSING_IN_SWITCH
      -> Kafka: upi.reconciliation.events

POST /api/v1/settlements/run
   └─ groups unsettled ledger entries into per-bank settlement batches
```

### Idempotency & Concurrency Guarantees
1. **Idempotency replay:** Same `clientTxnId` / `idempotencyKey` returns the original transaction (`duplicateDetected: true`) with zero second debit.
2. **Content deduplication:** Identical payer + payee + amount + note with a new client ID within 120 seconds is rejected with HTTP `409`.
3. **Database locking:** Unique constraints on `utr`, `client_txn_id`, `idempotency_key`; `@Version` optimistic locking on `payment_transactions`; `PESSIMISTIC_WRITE` row locks in deterministic ascending account-ID order on `upi_accounts` with settlement/reversal balance re-checks.

---

## Security & Hardening Summary

See **[SECURITY.md](SECURITY.md)** for the full vulnerability audit, applied fixes, and production deployment checklist.

Highlights already applied:
- **Row-locked balance updates** (`SELECT ... FOR UPDATE` in ascending account ID order) preventing concurrent double-spend & deadlocks.
- **HTTP security headers** (`SecurityHeadersFilter`): strict `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, `Cross-Origin-Opener-Policy: same-origin`, `Cache-Control: no-store` on `/api/*`, and `no-cache, must-revalidate` on static UI files.
- **PII masking** in `/api/v1/directory` (`accountNo` masked as `••••0001`; `phone` and `email` omitted).
- **Tightened CORS** (`APP_CORS_ALLOWED_ORIGINS`), strict **DTO validation bounds** (`@DecimalMax`, `@Digits`, `@Pattern`, `@Size`, `@Valid`), **safe error handling** (no stack trace leaks), and **XSS-safe DOM rendering** + formula-safe CSV exports.
- **Externalized config** via environment variables in `application.yml` and restricted Actuator health details.

---

## Seeded Dataset

- `database/01-schema.sql` — 12 PostgreSQL tables + indexes (idempotent `IF NOT EXISTS`)
- `database/02-seed.sql` — 6 banks, 12 accounts, 18 VPAs, **48 historical UPI transactions**, 88 double-entry ledger rows, 44 bank statement rows, 3 settlement batches, 1 historical reconciliation run
- `database/generate_seed.py` — deterministic dataset generator (`random.Random(20261226)`)
- `datasets/*.csv` — flat CSV exports of seeded tables for inspection and demos

Seeded VPA examples: `akshay.satyala@okhdfcbank`, `priya.nair@okicici`, `krishidost@oksbi` (merchant), `chai-point@okaxis` (merchant).

The seeded bank statement intentionally includes **4 reconciliation anomalies** (`MISSING_IN_BANK`, `AMOUNT_MISMATCH`, `STATUS_MISMATCH`, `MISSING_IN_SWITCH`) so reconciliation flags real breaks immediately.

---

## API Reference

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/health` | Live DB ping, `dbLatencyMs`, Kafka broker, transaction count |
| `GET` | `/api/v1/dashboard` | KPIs, `volumeByBank`, `dbLatencyMs`, simulator config, recent events, topics |
| `POST` | `/api/v1/payments/initiate` | Create UPI payment (validated, idempotent, async Kafka flow) |
| `GET` | `/api/v1/payments?status=&limit=` | List transactions |
| `GET` | `/api/v1/payments/{utr}` | Full lifecycle: transaction, events, retries, reversal, ledger |
| `POST` | `/api/v1/payments/{utr}/reverse` | Reverse a `SETTLED` payment |
| `GET` | `/api/v1/events?limit=` | Kafka-projected event audit stream |
| `GET` | `/api/v1/ledger?limit=` | Double-entry ledger rows |
| `GET` | `/api/v1/directory` | Banks, PII-masked accounts, and active VPAs |
| `POST` | `/api/v1/reconciliation/run` | Run ledger vs bank clearing reconciliation |
| `GET` | `/api/v1/reconciliation/report` | Reconciliation runs and breaks |
| `POST` | `/api/v1/reconciliation/breaks/{id}/resolve` | Mark a break resolved |
| `GET` | `/api/v1/settlements` | Settlement batches |
| `POST` | `/api/v1/settlements/run` | Generate settlement batches from unsettled ledger entries |
| `GET/PUT` | `/api/v1/simulator/config` | `failureRate`, `latencyMs`, `forceFailure`, `forcedUtr` (`@Valid`) |

Example payment:
```powershell
Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/api/v1/payments/initiate' `
  -ContentType 'application/json' `
  -Body '{"clientTxnId":"DEMO-001","payerVpa":"akshay.satyala@okhdfcbank","payeeVpa":"chai-point@okaxis","amount":250.00,"note":"Coffee"}'
```

---

## Project Structure

```text
UPI-Style Payment Switch Simulator/
├── README.md                    # Project overview, AKVORA branding & author details
├── ARCHITECTURE.md              # Architecture, state machine & double-entry invariants
├── SECURITY.md                  # Security audit, applied hardening & production checklist
├── start-all.ps1 / stop-all.ps1 / status.ps1 / test-api.ps1 / reset-db.ps1
├── docker-compose.yml
├── database/
│   ├── 01-schema.sql            # PostgreSQL schema (12 tables)
│   ├── 02-seed.sql              # Deterministic realistic seed data
│   └── generate_seed.py         # Seed generator script
├── datasets/*.csv               # CSV exports of seeded tables
├── tools/                       # Portable JDK 21, Maven, PostgreSQL 16, Kafka 3.9 + data
├── logs/                        # postgres.log, kafka.log, app.log
└── upi-switch-springboot/
    ├── pom.xml
    ├── Dockerfile
    └── src/main/
        ├── java/com/akshay/upiswitch/
        │   ├── config/          # KafkaTopicsConfig, SecurityHeadersFilter, WebConfig, ApiExceptionHandler
        │   ├── domain/          # JPA entities, PaymentStatus enum, 12 repositories
        │   ├── dto/             # Validated request/response/Kafka event DTOs
        │   ├── listener/        # BankSimulator, PaymentStatus, Reversal, RetryQueue, EventProjection
        │   ├── scheduler/       # RetryScheduler (exponential backoff)
        │   ├── service/         # Switch, Ledger, VpaResolver, Reconciliation, Settlement, Audit
        │   └── controller/      # REST APIs
        └── resources/
            ├── application.yml  # Env-configurable datasource, Kafka, CORS & Actuator
            └── static/
                ├── index.html   # AKVORA branded dashboard shell
                ├── styles.css   # Royal Navy / Burnished Gold / Porcelain design system
                ├── app.js       # Dynamic SPA, charts, command palette & inspector drawer
                └── assets/
                    ├── akvora-logo-full.png
                    ├── akvora-mark.png
                    └── akvora-favicon.png
```

See **[ARCHITECTURE.md](ARCHITECTURE.md)** for the data model and **[SECURITY.md](SECURITY.md)** for hardening details.
