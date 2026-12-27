# Architecture & Design Notes

## Components

| Layer | Implementation | Responsibility |
|---|---|---|
| Edge | Spring MVC REST + `SecurityHeadersFilter` + AKVORA static dashboard | Security headers, CSP, idempotency gate, validation, live UI |
| Core switch | `PaymentSwitchService` | VPA resolution, dedupe, UTR generation, balance pre-check, routing |
| Message bus | Apache Kafka 3.9 KRaft, 6 topics | Asynchronous bank hop, retry commands, reversal commands, audit events, reconciliation events |
| Bank host simulator | `BankSimulatorListener` | Deterministic per-(UTR, attempt) APPROVED / TIMEOUT / DECLINED |
| State projection | `PaymentStatusListener`, `ReversalListener` | `PESSIMISTIC_WRITE` row-locked balance updates, double-entry ledger, bank statement feed, status transitions |
| Retry engine | `RetryScheduler` + `upi.payment.retries` | Exponential backoff (2s, 4s, 6s), max 3 retries, `retry_attempts` audit |
| Audit projection | `EventProjectionListener` | Persists every `upi.payment.events` message into `transaction_events` |
| Clearing | `ReconciliationService`, `SettlementService` | Ledger vs bank statement breaks, per-bank settlement batches |

## Kafka Topics

| Topic | Producer | Consumer |
|---|---|---|
| `upi.payment.requests` | `PaymentSwitchService`, `RetryScheduler` | `BankSimulatorListener` |
| `upi.bank.responses` | `BankSimulatorListener` | `PaymentStatusListener` |
| `upi.payment.retries` | `PaymentStatusListener` | `RetryQueueListener` |
| `upi.reversal.requests` | `PaymentSwitchService` | `ReversalListener` |
| `upi.payment.events` | `AuditService` (all state transitions) | `EventProjectionListener` |
| `upi.reconciliation.events` | `ReconciliationService` | Available for downstream consumers / `kafka-console-consumer` |

All messages use `SwitchEvent` JSON; partition key is the UTR (or run ID), preserving per-transaction ordering.

## PostgreSQL Tables (12)

`banks`, `upi_accounts`, `upi_handles`, `payment_transactions`, `transaction_events`, `retry_attempts`, `reversals`, `ledger_entries`, `settlement_batches`, `bank_statement_entries`, `reconciliation_runs`, `reconciliation_breaks`.

## Payment State Machine

```
INITIATED ──BANK_APPROVED──> SETTLED ──REVERSAL_REQUESTED──> REVERSED
    │
    ├──BANK_TIMEOUT──> RETRY_PENDING ──(RetryScheduler, up to 3)──> INITIATED
    │                        │
    │                        └──max retries exhausted──> FAILED
    └──BANK_DECLINED / INSUFFICIENT_FUNDS──> FAILED
```

Every handler is idempotent: terminal states ignore duplicate Kafka deliveries; DB unique keys block duplicate UTR/clientTxnId/idempotencyKey; `@Version` protects concurrent status updates; `PESSIMISTIC_WRITE` row locks acquired in ascending account-ID order prevent lost updates and deadlocks on `upi_accounts.balance`.

See `SECURITY.md` for security controls and the production readiness checklist.

## Double-Entry Invariant

For every `SETTLED` payment of amount `A`:
- `DR ACC-<payer account>` = `A`
- `CR ACC-<payee account>` = `A`
- payer balance `-= A`, payee balance `+= A`
- matching `DR POSTED` row in `bank_statement_entries`

For every `REVERSED` payment, compensating entries (`CR payer`, `DR payee`) and a `CR POSTED` bank statement row restore the invariant.

## Reconciliation Rules

Compares `ledger_entries` (`UPI_PAYMENT` + `DR`) against `bank_statement_entries` (`DR`) by UTR:
- switch UTR absent in bank → `MISSING_IN_BANK`
- amount differs → `AMOUNT_MISMATCH`
- bank status `REVERSED` while switch `SETTLED` → `STATUS_MISMATCH`
- bank UTR absent in switch → `MISSING_IN_SWITCH`
