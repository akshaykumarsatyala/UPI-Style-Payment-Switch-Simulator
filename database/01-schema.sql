-- =============================================================================
-- UPI-Style Payment Switch Simulator - PostgreSQL Schema
-- Author: Akshay Kumar Satyala
-- Safe to re-run: every statement uses IF NOT EXISTS.
-- =============================================================================

CREATE TABLE IF NOT EXISTS banks (
    bank_code           VARCHAR(16) PRIMARY KEY,
    bank_name           VARCHAR(100) NOT NULL,
    ifsc_prefix         VARCHAR(12) NOT NULL,
    settlement_account  VARCHAR(40),
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS upi_accounts (
    id            BIGSERIAL PRIMARY KEY,
    account_no    VARCHAR(32) NOT NULL UNIQUE,
    bank_code     VARCHAR(16) NOT NULL REFERENCES banks(bank_code),
    holder_name   VARCHAR(120) NOT NULL,
    balance       NUMERIC(16,2) NOT NULL DEFAULT 0.00,
    phone         VARCHAR(20),
    email         VARCHAR(120),
    kyc_status    VARCHAR(20) NOT NULL DEFAULT 'VERIFIED',
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS upi_handles (
    id                BIGSERIAL PRIMARY KEY,
    vpa               VARCHAR(120) NOT NULL UNIQUE,
    account_id        BIGINT NOT NULL REFERENCES upi_accounts(id),
    handle_type       VARCHAR(20) NOT NULL DEFAULT 'PERSONAL',
    merchant_category VARCHAR(80),
    active            BOOLEAN NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS payment_transactions (
    id                BIGSERIAL PRIMARY KEY,
    utr               VARCHAR(40) NOT NULL UNIQUE,
    client_txn_id     VARCHAR(80) NOT NULL UNIQUE,
    idempotency_key   VARCHAR(120) NOT NULL UNIQUE,
    request_hash      VARCHAR(64) NOT NULL,
    payer_vpa         VARCHAR(120) NOT NULL,
    payee_vpa         VARCHAR(120) NOT NULL,
    payer_bank_code   VARCHAR(16) NOT NULL,
    payee_bank_code   VARCHAR(16) NOT NULL,
    amount            NUMERIC(16,2) NOT NULL,
    currency          VARCHAR(8) NOT NULL DEFAULT 'INR',
    note              VARCHAR(200),
    status            VARCHAR(24) NOT NULL,
    failure_reason    VARCHAR(255),
    bank_reference    VARCHAR(60),
    retry_count       INTEGER NOT NULL DEFAULT 0,
    max_retries       INTEGER NOT NULL DEFAULT 3,
    next_retry_at     TIMESTAMP,
    is_retry          BOOLEAN NOT NULL DEFAULT FALSE,
    settled_at        TIMESTAMP,
    reversed_at       TIMESTAMP,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version           BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS transaction_events (
    id          BIGSERIAL PRIMARY KEY,
    utr         VARCHAR(40) NOT NULL,
    event_type  VARCHAR(40) NOT NULL,
    source      VARCHAR(60) NOT NULL,
    status      VARCHAR(24),
    detail      VARCHAR(500),
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS retry_attempts (
    id           BIGSERIAL PRIMARY KEY,
    utr          VARCHAR(40) NOT NULL,
    attempt_no   INTEGER NOT NULL,
    scheduled_at TIMESTAMP,
    executed_at  TIMESTAMP,
    outcome      VARCHAR(40),
    error_code   VARCHAR(100)
);

CREATE TABLE IF NOT EXISTS reversals (
    id             BIGSERIAL PRIMARY KEY,
    reversal_id    VARCHAR(40) NOT NULL UNIQUE,
    utr            VARCHAR(40) NOT NULL UNIQUE,
    amount         NUMERIC(16,2) NOT NULL,
    reason         VARCHAR(255),
    status         VARCHAR(24) NOT NULL,
    bank_reference VARCHAR(60),
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at   TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ledger_entries (
    id                  BIGSERIAL PRIMARY KEY,
    entry_id            VARCHAR(40) NOT NULL UNIQUE,
    utr                 VARCHAR(40) NOT NULL,
    account_code        VARCHAR(60) NOT NULL,
    bank_code           VARCHAR(16) NOT NULL,
    direction           VARCHAR(8) NOT NULL,
    amount              NUMERIC(16,2) NOT NULL,
    entry_type          VARCHAR(32) NOT NULL,
    description         VARCHAR(255),
    settlement_batch_id VARCHAR(40),
    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS settlement_batches (
    id              BIGSERIAL PRIMARY KEY,
    batch_id        VARCHAR(40) NOT NULL UNIQUE,
    bank_code       VARCHAR(16) NOT NULL REFERENCES banks(bank_code),
    net_amount      NUMERIC(16,2) NOT NULL,
    txn_count       INTEGER NOT NULL,
    status          VARCHAR(24) NOT NULL,
    settlement_date DATE,
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS bank_statement_entries (
    id          BIGSERIAL PRIMARY KEY,
    bank_ref    VARCHAR(60) NOT NULL UNIQUE,
    utr         VARCHAR(40) NOT NULL,
    bank_code   VARCHAR(16) NOT NULL,
    amount      NUMERIC(16,2) NOT NULL,
    direction   VARCHAR(8) NOT NULL,
    status      VARCHAR(24) NOT NULL,
    entry_date  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS reconciliation_runs (
    id                  BIGSERIAL PRIMARY KEY,
    run_id              VARCHAR(40) NOT NULL UNIQUE,
    run_at              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total_switch_entries INTEGER,
    total_bank_entries  INTEGER,
    matched_count       INTEGER,
    break_count         INTEGER,
    status              VARCHAR(24) NOT NULL,
    notes               VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS reconciliation_breaks (
    id             BIGSERIAL PRIMARY KEY,
    run_id         VARCHAR(40) NOT NULL,
    utr            VARCHAR(40) NOT NULL,
    break_type     VARCHAR(40) NOT NULL,
    switch_amount  NUMERIC(16,2),
    bank_amount    NUMERIC(16,2),
    reason         VARCHAR(255),
    resolved       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for switch hot paths
CREATE INDEX IF NOT EXISTS idx_txn_status_created ON payment_transactions(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_txn_retry ON payment_transactions(status, next_retry_at);
CREATE INDEX IF NOT EXISTS idx_events_utr ON transaction_events(utr, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ledger_utr ON ledger_entries(utr);
CREATE INDEX IF NOT EXISTS idx_statement_utr ON bank_statement_entries(utr);
CREATE INDEX IF NOT EXISTS idx_breaks_run ON reconciliation_breaks(run_id, resolved);
