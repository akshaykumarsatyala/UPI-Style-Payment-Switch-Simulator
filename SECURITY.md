<div align="center">
  <img src="upi-switch-springboot/src/main/resources/static/assets/akvora-logo-full.png" alt="AKVORA GROUP — Building a Better Tomorrow" width="300" />
  <h1>Security Audit &amp; Hardening Guide</h1>
  <p><strong>AKVORA · UPI-Style Payment Switch Simulator</strong> · Author: Akshay Kumar Satyala</p>
</div>

---

## Scope

This document tracks the defensive security controls implemented in the **AKVORA UPI Payment Switch Simulator** (localhost build) alongside the mandatory controls required before deploying to a public or production network.

---

## Controls Implemented

| Severity | Area | Finding | Fix Applied |
|---|---|---|---|
| **HIGH** | Concurrency / Ledger Integrity | Concurrent settlements or reversals could overwrite `upi_accounts.balance` (lost update / negative balance). | Added `PESSIMISTIC_WRITE` (`findByIdForUpdate`) in `UpiAccountRepository`; locked payer/payee rows in deterministic ascending account-ID order in `PaymentStatusListener` and `ReversalListener`; re-checked available balance before debiting/reversing. |
| **MEDIUM** | PII Exposure | `/api/v1/directory` returned full `UpiAccount` entities including raw `phone`, `email`, and unmasked `accountNo`. | Projected safe account maps in `SwitchController.directory()`: `phone` and `email` omitted, `accountNo` masked to `••••<last4>`. |
| **MEDIUM** | HTTP Security Headers | Missing CSP, clickjacking, MIME-sniffing, and cache-control protections. | Added `SecurityHeadersFilter` emitting `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, `Cross-Origin-Opener-Policy: same-origin`, `Cache-Control: no-store` on `/api/*`, and `no-cache, must-revalidate` on HTML/CSS/JS. |
| **MEDIUM** | CORS Policy | Wildcard `localhost:*` origins, unused `PATCH`/`DELETE` methods, and wildcard headers. | Tightened `WebConfig` to explicit configurable origins (`APP_CORS_ALLOWED_ORIGINS`, defaulting to `http://localhost:8080,http://127.0.0.1:8080`), explicit methods (`GET`, `POST`, `PUT`, `OPTIONS`), and explicit headers. |
| **MEDIUM** | Input Validation & Error Handling | Missing upper/scale bounds on amounts, unvalidated VPA/client ID formats, unvalidated simulator config, and raw exception risk. | Added `@DecimalMax`, `@Digits`, `@Pattern`, `@Size`, and `@Valid` across `PaymentInitiateRequest`, `ReverseRequest`, `SimulatorConfigRequest`, `SwitchController.updateConfig`, and `ReconciliationController.run`; added `HttpMessageNotReadableException` and generic catch-all handlers in `ApiExceptionHandler`. |
| **MEDIUM** | Client-Side XSS / CSV Injection | Inconsistent HTML escaping on badge classes, browser `prompt()`, and unescaped CSV exports. | Enforced `esc()` on all interpolated values, strict `BADGE_CLASS` whitelist, inline reversal confirmation form inside the drawer, and spreadsheet formula escaping in CSV exports. |
| **MEDIUM** | Health / Actuator Disclosure | Actuator exposed `show-details: always`; `/api/v1/health` returned hardcoded localhost strings without testing DB connectivity. | Set `management.endpoint.health.show-details: when_authorized`, externalized datasource/Kafka/CORS settings to environment variables in `application.yml`, and made `/api/v1/health` measure live DB ping latency (returning HTTP `503` if PostgreSQL is down). |
| **LOW** | Duplicate Hash & Kafka Error Logging | Concurrent identical-content requests could make `Optional` lookup fail; Kafka send errors were silently dropped. | Switched to `findFirstByRequestHashAndCreatedAtAfterOrderByCreatedAtDesc` in `PaymentSwitchService` and added `whenComplete` async error logging in `KafkaProducerService`. |

### Existing Baseline Strengths
- **SQL Injection Safe:** Parameterized Spring Data JPA queries throughout (no string-concatenated SQL).
- **Safe JPA Defaults:** `ddl-auto: none` and `open-in-view: false`.
- **Restricted Kafka Deserialization:** `spring.json.trusted.packages: com.akshay.upiswitch.*`.
- **Startup Stability:** `start-all.ps1` waits for `pg_isready.exe` before running `psql.exe` after unclean shutdowns.

---

## Required Before Public / Production Deployment

These items are intentionally left open for zero-friction **localhost** development and must be implemented before exposing the switch beyond `127.0.0.1`:

1. **Authentication & RBAC (HIGH):** Add Spring Security with OAuth2/JWT or API keys and roles (`VIEWER`, `OPS`, `ADMIN`) protecting payments, reversals, reconciliation, settlements, and simulator controls.
2. **Database Credentials & Transport (HIGH):** Remove local fallback DB passwords from `application.yml` and `docker-compose.yml`; load secrets from a vault/secret manager; switch PostgreSQL from `--auth=trust` to `scram-sha-256` with TLS; use Flyway or Liquibase instead of `sql.init.mode: always`.
3. **Seed Data Hygiene (MEDIUM):** Replace any personal-looking contact values in `database/02-seed.sql` with synthetic test data before publishing the repository publicly.
4. **Kafka Security & Outbox Pattern (MEDIUM):** Enable SASL/TLS on Kafka brokers, configure a Dead-Letter Topic (`DLT`) error handler for poison messages, and adopt the **Transactional Outbox** pattern instead of dual-writing DB + Kafka inside `@Transactional`.
5. **Rate Limiting & TLS Termination (LOW/MEDIUM):** Enforce per-client rate limits on write endpoints (`initiate`, `reverse`, `reconciliation/run`, `settlements/run`) and terminate HTTPS behind a reverse proxy.

---

## Reporting Issues

For issues related to this project, open a ticket in your repository tracker or contact the maintainer (**Akshay Kumar Satyala · AKVORA GROUP**) directly via your preferred public profile channel.
