#!/usr/bin/env python3
"""
Deterministic dataset generator for the UPI-Style Payment Switch Simulator.
Generates database/02-seed.sql and datasets/*.csv (realistic Indian UPI data).
Safe to re-run: SQL uses ON CONFLICT / NOT EXISTS guards.
"""
import csv
import hashlib
import os
import random
from datetime import datetime, timedelta

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB_DIR = os.path.join(ROOT, "database")
DATA_DIR = os.path.join(ROOT, "datasets")
os.makedirs(DATA_DIR, exist_ok=True)

RNG = random.Random(20261226)
BASE_TIME = datetime.now().replace(microsecond=0) - timedelta(days=10)


def q(value):
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, (int, float)):
        return str(value)
    return "'" + str(value).replace("'", "''") + "'"


def num(value):
    return f"{value:.2f}"


def ts(dt):
    return dt.strftime("%Y-%m-%d %H:%M:%S")


BANKS = [
    ("HDFC", "HDFC Bank", "HDFC000", "HDFC-SETTLEMENT-001"),
    ("ICICI", "ICICI Bank", "ICIC000", "ICICI-SETTLEMENT-001"),
    ("SBI", "State Bank of India", "SBIN000", "SBI-SETTLEMENT-001"),
    ("AXIS", "Axis Bank", "UTIB000", "AXIS-SETTLEMENT-001"),
    ("KOTAK", "Kotak Mahindra Bank", "KKBK000", "KOTAK-SETTLEMENT-001"),
    ("PNB", "Punjab National Bank", "PUNB000", "PNB-SETTLEMENT-001"),
]

# (account_no, bank_code, holder_name, balance, phone, email, kyc)
ACCOUNTS = [
    ("HDFC0000000001", "HDFC", "Akshay Kumar Satyala", 84520.50, "8143960739", "akshaysatyala@gmail.com", "VERIFIED"),
    ("ICICI0000000002", "ICICI", "Priya Nair", 62340.00, "9876543210", "priya.nair@example.in", "VERIFIED"),
    ("SBIN0000000003", "SBI", "Rahul Verma", 31275.25, "9123456780", "rahul.verma@example.in", "VERIFIED"),
    ("AXIS0000000004", "AXIS", "Meera Reddy", 98210.75, "9700123456", "meera.reddy@example.in", "VERIFIED"),
    ("KOTAK0000000005", "KOTAK", "Sandeep Kumar", 15400.00, "9988776655", "sandeep.k@example.in", "VERIFIED"),
    ("PUNB0000000006", "PNB", "Lakshmi Devi", 27650.40, "9333344444", "lakshmi.devi@example.in", "VERIFIED"),
    ("HDFC0000000007", "HDFC", "Venkatesh Rao", 45200.00, "9444455555", "venkatesh.rao@example.in", "VERIFIED"),
    ("ICICI0000000008", "ICICI", "Ananya Sharma", 53180.90, "9000011111", "ananya.sharma@example.in", "VERIFIED"),
    ("SBIN0000000009", "SBI", "KrishiDost Agri Tech Pvt Ltd", 218900.00, "8666677777", "ops@krishidost.in", "VERIFIED"),
    ("AXIS0000000010", "AXIS", "Chai Point Coffee", 76400.00, "8888899999", "billing@chaipoint.in", "VERIFIED"),
    ("KOTAK0000000011", "KOTAK", "Narasaraopet Seed Mart", 48950.00, "7777788888", "sales@seedmart.in", "VERIFIED"),
    ("PUNB0000000012", "PNB", "Ravi Teja", 11200.00, "9666688888", "ravi.teja@example.in", "VERIFIED"),
]

BANK_SUFFIX = {
    "HDFC": "okhdfcbank",
    "ICICI": "okicici",
    "SBI": "oksbi",
    "AXIS": "okaxis",
    "KOTAK": "okkotak",
    "PNB": "okpnb",
}

# (vpa, account_no, handle_type, merchant_category)
HANDLES = [
    ("akshay.satyala@okhdfcbank", "HDFC0000000001", "PERSONAL", None),
    ("akshay@okhdfcbank", "HDFC0000000001", "PERSONAL", None),
    ("priya.nair@okicici", "ICICI0000000002", "PERSONAL", None),
    ("rahul.verma@oksbi", "SBIN0000000003", "PERSONAL", None),
    ("meera.reddy@okaxis", "AXIS0000000004", "PERSONAL", None),
    ("sandeep.k@okkotak", "KOTAK0000000005", "PERSONAL", None),
    ("lakshmi.devi@okpnb", "PUNB0000000006", "PERSONAL", None),
    ("venkatesh.rao@okhdfcbank", "HDFC0000000007", "PERSONAL", None),
    ("ananya.sharma@okicici", "ICICI0000000008", "PERSONAL", None),
    ("krishidost@oksbi", "SBIN0000000009", "MERCHANT", "Agri Technology"),
    ("chai-point@okaxis", "AXIS0000000010", "MERCHANT", "Food & Beverage"),
    ("seedmart@okkotak", "KOTAK0000000011", "MERCHANT", "Agriculture Retail"),
    ("ravi.teja@okpnb", "PUNB0000000012", "PERSONAL", None),
    ("krishidost.pay@oksbi", "SBIN0000000009", "MERCHANT", "Agri Technology"),
    ("chaipoint.guntur@okaxis", "AXIS0000000010", "MERCHANT", "Food & Beverage"),
    ("farmers.market@okhdfcbank", "HDFC0000000001", "MERCHANT", "Marketplace"),
    ("priya.shop@okicici", "ICICI0000000002", "MERCHANT", "Retail"),
    ("meera.foods@okaxis", "AXIS0000000010", "MERCHANT", "Food & Beverage"),
]

ACCOUNT_BY_NO = {a[0]: a for a in ACCOUNTS}
VPA_TO_ACCOUNT = {h[0]: h[1] for h in HANDLES}
PERSONAL_VPAS = [h[0] for h in HANDLES if h[2] == "PERSONAL"]
MERCHANT_VPAS = [h[0] for h in HANDLES if h[2] == "MERCHANT"]

AMOUNTS = [49.00, 75.00, 120.00, 150.00, 199.00, 250.00, 320.00, 450.00,
           500.00, 750.00, 899.00, 1200.00, 1500.00, 2200.00, 3500.00,
           4800.00, 6500.00, 12000.00]
NOTES = ["Coffee", "Grocery", "Bus ticket", "Farmer payment", "Seed purchase",
         "Bill split", "Merchant settlement", "Fertilizer", "Savings transfer",
         "Rent share", "Lunch", "Auto fare", "Crop advisory fee", "Dairy payment"]

TXN_COUNT = 48
TXNS = []
for i in range(TXN_COUNT):
    payer = RNG.choice(PERSONAL_VPAS)
    payee = RNG.choice(MERCHANT_VPAS if i % 3 == 0 else PERSONAL_VPAS)
    while payer == payee:
        payee = RNG.choice(PERSONAL_VPAS + MERCHANT_VPAS)
    payer_acc = ACCOUNT_BY_NO[VPA_TO_ACCOUNT[payer]]
    payee_acc = ACCOUNT_BY_NO[VPA_TO_ACCOUNT[payee]]
    created = BASE_TIME + timedelta(minutes=17 * i + RNG.randint(0, 15))
    utr = f"UTR2612{i + 1:08d}"
    client_id = f"CLT-2612-{i + 1:05d}"
    amount = RNG.choice(AMOUNTS)
    note = RNG.choice(NOTES)
    req_hash = hashlib.sha256(f"{client_id}|{payer}|{payee}|{amount:.2f}".encode()).hexdigest()
    if i in (4, 19, 33, 44):
        status = "FAILED"
        fail_reason = RNG.choice(["BANK_DECLINED_INSUFFICIENT_FUNDS", "PAYEE_BANK_UNREACHABLE", "UPI_PIN_EXPIRED"])
    elif i in (9, 27):
        status = "REVERSED"
        fail_reason = None
    elif i in (38, 41):
        status = "RETRY_PENDING"
        fail_reason = "BANK_TIMEOUT_TRANSIENT"
    else:
        status = "SETTLED"
        fail_reason = None
    TXNS.append({
        "i": i, "utr": utr, "client_txn_id": client_id,
        "idempotency_key": f"IDEM-{utr}", "request_hash": req_hash,
        "payer_vpa": payer, "payee_vpa": payee,
        "payer_bank": payer_acc[1], "payee_bank": payee_acc[1],
        "payer_account": payer_acc[0], "payee_account": payee_acc[0],
        "amount": amount, "note": note, "status": status,
        "failure_reason": fail_reason, "created": created,
        "bank_reference": f"BNKREF{i + 1:09d}" if status in ("SETTLED", "REVERSED") else None,
        "settled_at": created + timedelta(seconds=RNG.randint(2, 9)) if status in ("SETTLED", "REVERSED") else None,
        "reversed_at": created + timedelta(minutes=RNG.randint(5, 40)) if status == "REVERSED" else None,
        "retry_count": 1 if status == "RETRY_PENDING" else (2 if status == "FAILED" and i == 19 else 0),
    })

LEDGER = []
STATEMENT = []
REVERSALS = []
EVENTS = []
RETRIES = []

for t in TXNS:
    i = t["i"]
    utr = t["utr"]
    dr_code = "ACC-" + t["payer_account"]
    cr_code = "ACC-" + t["payee_account"]
    ts_created = t["created"]
    EVENTS.append((utr, "PAYMENT_INITIATED", "SWITCH", "INITIATED",
                   f"Client {t['client_txn_id']} routed {t['payer_bank']} -> {t['payee_bank']}", ts_created))
    if t["status"] == "SETTLED" or t["status"] == "REVERSED":
        settled = t["settled_at"]
        LEDGER.append((f"LED-DR-{i + 1:06d}", utr, dr_code, t["payer_bank"], "DR", t["amount"],
                       "UPI_PAYMENT", f"UPI debit {t['payer_vpa']} -> {t['payee_vpa']}", settled))
        LEDGER.append((f"LED-CR-{i + 1:06d}", utr, cr_code, t["payee_bank"], "CR", t["amount"],
                       "UPI_PAYMENT", f"UPI credit from {t['payer_vpa']}", settled))
        EVENTS.append((utr, "BANK_APPROVED", "KAFKA:upi.bank.responses", "SETTLED",
                       f"Bank ref {t['bank_reference']} approved", settled))
        # Simulated NPCI / bank statement feed, with deliberate reconciliation anomalies
        if i == 3:
            pass  # MISSING_IN_BANK
        elif i == 7:
            STATEMENT.append((f"NPCI-REF{i + 1:09d}", utr, t["payer_bank"], t["amount"] - 50.00,
                              "DR", "POSTED", settled + timedelta(seconds=3)))  # AMOUNT_MISMATCH
        elif i == 11:
            STATEMENT.append((f"NPCI-REF{i + 1:09d}", utr, t["payer_bank"], t["amount"],
                              "DR", "REVERSED", settled + timedelta(seconds=3)))  # STATUS_MISMATCH
        else:
            STATEMENT.append((f"NPCI-REF{i + 1:09d}", utr, t["payer_bank"], t["amount"],
                              "DR", "POSTED", settled + timedelta(seconds=3)))
        if t["status"] == "REVERSED":
            rev_time = t["reversed_at"]
            rev_id = f"REV-2612-{i + 1:05d}"
            reason = "PAYEE_BANK_RETURN" if i == 9 else "CUSTOMER_DISPUTE"
            REVERSALS.append((rev_id, utr, t["amount"], reason, "PROCESSED",
                              f"REVREF{i + 1:09d}", rev_time, rev_time))
            LEDGER.append((f"LED-RCR-{i + 1:06d}", utr, dr_code, t["payer_bank"], "CR", t["amount"],
                           "UPI_REVERSAL", f"Reversal {rev_id} credit back to payer", rev_time))
            LEDGER.append((f"LED-RDR-{i + 1:06d}", utr, cr_code, t["payee_bank"], "DR", t["amount"],
                           "UPI_REVERSAL", f"Reversal {rev_id} debit from payee", rev_time))
            STATEMENT.append((f"NPCI-REV{i + 1:09d}", utr, t["payer_bank"], t["amount"],
                              "CR", "POSTED", rev_time))
            EVENTS.append((utr, "PAYMENT_REVERSED", "KAFKA:upi.reversal.requests", "REVERSED",
                           f"Reversal {rev_id} processed: {reason}", rev_time))
    elif t["status"] == "FAILED":
        EVENTS.append((utr, "BANK_DECLINED", "KAFKA:upi.bank.responses", "FAILED",
                       t["failure_reason"], t["created"] + timedelta(seconds=4)))
        if t["retry_count"] > 0:
            RETRIES.append((utr, 1, t["created"] + timedelta(seconds=6),
                            t["created"] + timedelta(seconds=6), "BANK_TIMEOUT_TRANSIENT",
                            "BANK_TIMEOUT_TRANSIENT"))
            RETRIES.append((utr, 2, t["created"] + timedelta(seconds=16),
                            t["created"] + timedelta(seconds=16), "FAILED", t["failure_reason"]))
    elif t["status"] == "RETRY_PENDING":
        EVENTS.append((utr, "RETRY_SCHEDULED", "KAFKA:upi.payment.retries", "RETRY_PENDING",
                       "Transient bank timeout; exponential backoff scheduled", t["created"] + timedelta(seconds=5)))
        RETRIES.append((utr, 1, t["created"] + timedelta(seconds=6),
                        t["created"] + timedelta(seconds=6), "RETRY_SCHEDULED", "BANK_TIMEOUT_TRANSIENT"))

# Extra bank-statement UTR that does not exist in the switch -> MISSING_IN_SWITCH
STATEMENT.append(("NPCI-REF999999999", "UTR261299999999", "HDFC", 1200.00,
                  "DR", "POSTED", BASE_TIME + timedelta(hours=3)))

BATCHES = []
for bank in ("HDFC", "ICICI", "SBI"):
    rows = [t for t in TXNS if t["status"] in ("SETTLED", "REVERSED")
            and t["payer_bank"] == bank and t["settled_at"] is not None]
    BATCHES.append((f"SET-{bank}-20261225", bank, sum(t["amount"] for t in rows),
                    len(rows), "SETTLED", t["settled_at"].date() if rows else BASE_TIME.date()))

# Historical reconciliation run with 2 sample breaks
HIST_BREAKS = [
    ("REC-20261225-001", "UTR261200000004", "MISSING_IN_BANK",
     next(t["amount"] for t in TXNS if t["utr"] == "UTR261200000004"), None,
     "Settled in switch ledger; absent from NPCI bank statement", False),
    ("REC-20261225-001", "UTR261200000008", "AMOUNT_MISMATCH",
     next(t["amount"] for t in TXNS if t["utr"] == "UTR261200000008"),
     next(t["amount"] for t in TXNS if t["utr"] == "UTR261200000008") - 50.00,
     "Bank statement amount is 50.00 lower than switch ledger", False),
]

# -----------------------------------------------------------------------------
# Write SQL
# -----------------------------------------------------------------------------
lines = [
    "-- =============================================================================",
    "-- UPI-Style Payment Switch Simulator - Realistic Seed Dataset",
    "-- Generated by database/generate_seed.py (deterministic, re-run safe)",
    f"-- Generated at: {ts(datetime.now())}",
    "-- =============================================================================",
    "",
    "-- Banks",
]
for b in BANKS:
    lines.append("INSERT INTO banks (bank_code, bank_name, ifsc_prefix, settlement_account, active) VALUES "
                 f"({q(b[0])}, {q(b[1])}, {q(b[2])}, {q(b[3])}, TRUE) ON CONFLICT (bank_code) DO NOTHING;")

lines += ["", "-- UPI Accounts"]
for a in ACCOUNTS:
    lines.append("INSERT INTO upi_accounts (account_no, bank_code, holder_name, balance, phone, email, kyc_status, active) VALUES "
                 f"({q(a[0])}, {q(a[1])}, {q(a[2])}, {num(a[3])}, {q(a[4])}, {q(a[5])}, {q(a[6])}, TRUE) "
                 "ON CONFLICT (account_no) DO NOTHING;")

lines += ["", "-- UPI Handles (VPAs)"]
for h in HANDLES:
    lines.append("INSERT INTO upi_handles (vpa, account_id, handle_type, merchant_category, active) VALUES "
                 f"({q(h[0])}, (SELECT id FROM upi_accounts WHERE account_no = {q(h[1])}), "
                 f"{q(h[2])}, {q(h[3])}, TRUE) ON CONFLICT (vpa) DO NOTHING;")

lines += ["", "-- Historical Payment Transactions"]
for t in TXNS:
    lines.append(
        "INSERT INTO payment_transactions "
        "(utr, client_txn_id, idempotency_key, request_hash, payer_vpa, payee_vpa, "
        " payer_bank_code, payee_bank_code, amount, currency, note, status, failure_reason, "
        " bank_reference, retry_count, max_retries, next_retry_at, is_retry, settled_at, reversed_at, created_at, updated_at) "
        "VALUES "
        f"({q(t['utr'])}, {q(t['client_txn_id'])}, {q(t['idempotency_key'])}, {q(t['request_hash'])}, "
        f"{q(t['payer_vpa'])}, {q(t['payee_vpa'])}, {q(t['payer_bank'])}, {q(t['payee_bank'])}, "
        f"{num(t['amount'])}, 'INR', {q(t['note'])}, {q(t['status'])}, {q(t['failure_reason'])}, "
        f"{q(t['bank_reference'])}, {t['retry_count']}, 3, "
        f"{q(ts(t['created'] + timedelta(minutes=4))) if t['status'] == 'RETRY_PENDING' else 'NULL'}, "
        f"FALSE, {q(ts(t['settled_at'])) if t['settled_at'] else 'NULL'}, "
        f"{q(ts(t['reversed_at'])) if t['reversed_at'] else 'NULL'}, {q(ts(t['created']))}, {q(ts(t['created']))}) "
        "ON CONFLICT (utr) DO NOTHING;"
    )

lines += ["", "-- Double-Entry Ledger"]
for e in LEDGER:
    lines.append(
        "INSERT INTO ledger_entries (entry_id, utr, account_code, bank_code, direction, amount, entry_type, description, created_at) "
        "VALUES "
        f"({q(e[0])}, {q(e[1])}, {q(e[2])}, {q(e[3])}, {q(e[4])}, {num(e[5])}, {q(e[6])}, {q(e[7])}, {q(ts(e[8]))}) "
        "ON CONFLICT (entry_id) DO NOTHING;"
    )

lines += ["", "-- Simulated Bank / NPCI Statement Feed"]
for s in STATEMENT:
    lines.append(
        "INSERT INTO bank_statement_entries (bank_ref, utr, bank_code, amount, direction, status, entry_date) "
        f"VALUES ({q(s[0])}, {q(s[1])}, {q(s[2])}, {num(s[3])}, {q(s[4])}, {q(s[5])}, {q(ts(s[6]))}) "
        "ON CONFLICT (bank_ref) DO NOTHING;"
    )

lines += ["", "-- Reversals"]
for r in REVERSALS:
    lines.append(
        "INSERT INTO reversals (reversal_id, utr, amount, reason, status, bank_reference, created_at, processed_at) "
        f"VALUES ({q(r[0])}, {q(r[1])}, {num(r[2])}, {q(r[3])}, {q(r[4])}, {q(r[5])}, {q(ts(r[6]))}, {q(ts(r[7]))}) "
        "ON CONFLICT (reversal_id) DO NOTHING;"
    )

lines += ["", "-- Transaction Audit Events"]
for ev in EVENTS:
    lines.append(
        "INSERT INTO transaction_events (utr, event_type, source, status, detail, created_at) "
        f"SELECT {q(ev[0])}, {q(ev[1])}, {q(ev[2])}, {q(ev[3])}, {q(ev[4])}, {q(ts(ev[5]))} "
        "WHERE NOT EXISTS (SELECT 1 FROM transaction_events "
        f"WHERE utr = {q(ev[0])} AND event_type = {q(ev[1])});"
    )

lines += ["", "-- Retry Attempts"]
for r in RETRIES:
    lines.append(
        "INSERT INTO retry_attempts (utr, attempt_no, scheduled_at, executed_at, outcome, error_code) "
        f"SELECT {q(r[0])}, {r[1]}, {q(ts(r[2]))}, {q(ts(r[3]))}, {q(r[4])}, {q(r[5])} "
        "WHERE NOT EXISTS (SELECT 1 FROM retry_attempts "
        f"WHERE utr = {q(r[0])} AND attempt_no = {r[1]});"
    )

lines += ["", "-- Settlement Batches"]
for b in BATCHES:
    lines.append(
        "INSERT INTO settlement_batches (batch_id, bank_code, net_amount, txn_count, status, settlement_date) "
        f"VALUES ({q(b[0])}, {q(b[1])}, {num(b[2])}, {b[3]}, {q(b[4])}, {q(str(b[5]))}) "
        "ON CONFLICT (batch_id) DO NOTHING;"
    )

lines += ["", "-- Historical Reconciliation Run"]
lines.append(
    "INSERT INTO reconciliation_runs (run_id, run_at, total_switch_entries, total_bank_entries, matched_count, break_count, status, notes) "
    f"VALUES ('REC-20261225-001', {q(ts(BASE_TIME + timedelta(days=1)))}, {len(LEDGER)}, {len(STATEMENT)}, "
    f"{len(LEDGER) - 2}, 2, 'COMPLETED_WITH_BREAKS', 'Nightly NPCI clearing reconciliation') "
    "ON CONFLICT (run_id) DO NOTHING;"
)
for b in HIST_BREAKS:
    lines.append(
        "INSERT INTO reconciliation_breaks (run_id, utr, break_type, switch_amount, bank_amount, reason, resolved) "
        f"SELECT {q(b[0])}, {q(b[1])}, {q(b[2])}, {num(b[3])}, "
        f"{num(b[4]) if b[4] is not None else 'NULL'}, {q(b[5])}, FALSE "
        "WHERE NOT EXISTS (SELECT 1 FROM reconciliation_breaks WHERE run_id = "
        f"{q(b[0])} AND utr = {q(b[1])} AND break_type = {q(b[2])});"
    )

with open(os.path.join(DB_DIR, "02-seed.sql"), "w", encoding="utf-8") as f:
    f.write("\n".join(lines) + "\n")

# -----------------------------------------------------------------------------
# Write CSV datasets
# -----------------------------------------------------------------------------
def write_csv(name, header, rows):
    with open(os.path.join(DATA_DIR, name), "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(header)
        w.writerows(rows)

write_csv("banks.csv", ["bank_code", "bank_name", "ifsc_prefix", "settlement_account"], BANKS)
write_csv("upi_accounts.csv", ["account_no", "bank_code", "holder_name", "balance", "phone", "email", "kyc_status"], ACCOUNTS)
write_csv("upi_handles.csv", ["vpa", "account_no", "handle_type", "merchant_category"], [(h[0], h[1], h[2], h[3] or "") for h in HANDLES])
write_csv("payment_transactions.csv",
          ["utr", "client_txn_id", "payer_vpa", "payee_vpa", "amount", "status", "note", "created_at"],
          [(t["utr"], t["client_txn_id"], t["payer_vpa"], t["payee_vpa"], num(t["amount"]),
            t["status"], t["note"], ts(t["created"])) for t in TXNS])
write_csv("ledger_entries.csv",
          ["entry_id", "utr", "account_code", "bank_code", "direction", "amount", "entry_type", "created_at"],
          [(e[0], e[1], e[2], e[3], e[4], num(e[5]), e[6], ts(e[8])) for e in LEDGER])
write_csv("bank_statement_entries.csv",
          ["bank_ref", "utr", "bank_code", "amount", "direction", "status", "entry_date"],
          [(s[0], s[1], s[2], num(s[3]), s[4], s[5], ts(s[6])) for s in STATEMENT])
write_csv("settlement_batches.csv",
          ["batch_id", "bank_code", "net_amount", "txn_count", "status", "settlement_date"],
          [(b[0], b[1], num(b[2]), b[3], b[4], str(b[5])) for b in BATCHES])
write_csv("reconciliation_breaks.csv",
          ["run_id", "utr", "break_type", "switch_amount", "bank_amount", "reason"],
          [(b[0], b[1], b[2], num(b[3]), num(b[4]) if b[4] is not None else "", b[5]) for b in HIST_BREAKS])

print(f"Generated {len(TXNS)} transactions, {len(LEDGER)} ledger entries, "
      f"{len(STATEMENT)} bank statement rows, {len(HANDLES)} VPAs, {len(ACCOUNTS)} accounts.")
