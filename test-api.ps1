<# End-to-end API smoke test against the running simulator #>
$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080/api/v1'
$failures = 0

function Assert([bool]$cond, [string]$msg) {
    if ($cond) { Write-Output ("   PASS  " + $msg) }
    else { Write-Output ("   FAIL  " + $msg); $script:failures++ }
}

function Wait-Terminal([string]$utr, [int]$timeoutSec = 45) {
    for ($i = 0; $i -lt $timeoutSec; $i++) {
        $d = Invoke-RestMethod "$base/payments/$utr"
        if ($d.transaction.status -in @('SETTLED', 'FAILED', 'REVERSED')) { return $d }
        Start-Sleep -Seconds 1
    }
    return (Invoke-RestMethod "$base/payments/$utr")
}

function Wait-ForStatus([string]$utr, [string]$expected, [int]$timeoutSec = 30) {
    for ($i = 0; $i -lt $timeoutSec; $i++) {
        $d = Invoke-RestMethod "$base/payments/$utr"
        if ($d.transaction.status -eq $expected) { return $d }
        Start-Sleep -Seconds 1
    }
    return (Invoke-RestMethod "$base/payments/$utr")
}

Write-Output '1) Health'
$h = Invoke-RestMethod "$base/health"
Write-Output ("   " + $h.status + " | txns=" + $h.transactions)
Assert ($h.status -eq 'UP') 'health endpoint UP'

Write-Output '2) Dashboard'
$d = Invoke-RestMethod "$base/dashboard"
Write-Output ("   settled=" + $d.settledCount + " volume=" + $d.settledVolume + " successRate=" + $d.successRate + "%")
Assert ($d.banks -eq 6 -and $d.accounts -eq 12 -and $d.activeVpas -eq 18) 'seeded directory loaded'

# 3) Normal payment through Kafka -> bank simulator -> double-entry ledger
$clientTxn = 'SMOKE-' + [Guid]::NewGuid().ToString('N').Substring(0, 12)
$payload = @{
    clientTxnId = $clientTxn
    payerVpa    = 'akshay.satyala@okhdfcbank'
    payeeVpa    = 'chai-point@okaxis'
    amount      = 125.50
    note        = 'API smoke test'
} | ConvertTo-Json

Write-Output '3) Initiate payment (Kafka -> bank simulator -> ledger)'
Invoke-RestMethod -Method Put -Uri "$base/simulator/config" -ContentType 'application/json' -Body '{"failureRate":0.0,"latencyMs":180,"forcedUtr":""}' | Out-Null
$r1 = Invoke-RestMethod -Method Post -Uri "$base/payments/initiate" -Body $payload -ContentType 'application/json'
Write-Output ("   UTR=" + $r1.utr + " status=" + $r1.status + " duplicate=" + $r1.duplicateDetected)
$detail = Wait-Terminal $r1.utr
Write-Output ("   Final status=" + $detail.transaction.status + " | events=" + $detail.events.Count + " | ledger=" + $detail.ledger.Count)
Assert ($detail.transaction.status -eq 'SETTLED') 'payment settled via Kafka'
Assert ($detail.events.Count -ge 2) 'audit events projected from Kafka'
Assert ($detail.ledger.Count -eq 2) 'double-entry ledger posted'

Write-Output '4) Idempotent replay (same clientTxnId)'
$r2 = Invoke-RestMethod -Method Post -Uri "$base/payments/initiate" -Body $payload -ContentType 'application/json'
Write-Output ("   same UTR=" + ($r2.utr -eq $r1.utr) + " duplicateDetected=" + $r2.duplicateDetected)
Assert ($r2.utr -eq $r1.utr -and $r2.duplicateDetected) 'idempotent replay returns original UTR'

Write-Output '5) Duplicate-content detection (new clientTxnId, same payment details)'
$dupPayload = $payload | ConvertFrom-Json
$dupPayload.clientTxnId = $clientTxn + '-DUP'
$dupStatus = 0
try {
    Invoke-RestMethod -Method Post -Uri "$base/payments/initiate" -Body ($dupPayload | ConvertTo-Json) -ContentType 'application/json' | Out-Null
} catch {
    $dupStatus = [int]$_.Exception.Response.StatusCode
}
Write-Output ("   HTTP status=" + $dupStatus)
Assert ($dupStatus -eq 409) 'duplicate content rejected with HTTP 409'

# 6) Deterministic transient timeout -> exponential-backoff retry -> settlement
Write-Output '6) Transient bank timeout -> retry -> settlement'
Invoke-RestMethod -Method Put -Uri "$base/simulator/config" -ContentType 'application/json' -Body '{"failureRate":0.0,"latencyMs":1200}' | Out-Null
$retryTxn = 'RETRY-' + [Guid]::NewGuid().ToString('N').Substring(0, 12)
$retryPayload = @{
    clientTxnId = $retryTxn
    payerVpa    = 'priya.nair@okicici'
    payeeVpa    = 'krishidost@oksbi'
    amount      = 420.00
    note        = 'Retry smoke test'
} | ConvertTo-Json
$r3 = Invoke-RestMethod -Method Post -Uri "$base/payments/initiate" -Body $retryPayload -ContentType 'application/json'
Invoke-RestMethod -Method Put -Uri "$base/simulator/config" -ContentType 'application/json' -Body ('{"forcedUtr":"' + $r3.utr + '"}') | Out-Null
$retryDetail = Wait-Terminal $r3.utr
Write-Output ("   UTR=" + $r3.utr + " final status=" + $retryDetail.transaction.status + " retryCount=" + $retryDetail.transaction.retryCount + " retryAttempts=" + $retryDetail.retries.Count)
Assert ($retryDetail.transaction.status -eq 'SETTLED') 'retried payment eventually settled'
Assert ($retryDetail.transaction.retryCount -ge 1 -and $retryDetail.retries.Count -ge 1) 'retry attempt recorded'
Invoke-RestMethod -Method Put -Uri "$base/simulator/config" -ContentType 'application/json' -Body '{"failureRate":0.15,"latencyMs":180,"forcedUtr":""}' | Out-Null

Write-Output '7) Reconciliation run'
$rec = Invoke-RestMethod -Method Post -Uri "$base/reconciliation/run" -ContentType 'application/json' -Body '{}'
Write-Output ("   run=" + $rec.run.runId + " matched=" + $rec.run.matchedCount + " breaks=" + $rec.run.breakCount)
Assert ($rec.run.breakCount -ge 1) 'reconciliation detects seeded breaks'

Write-Output '8) Reversal of settled payment'
$rev = Invoke-RestMethod -Method Post -Uri "$base/payments/$($r1.utr)/reverse" -ContentType 'application/json' -Body '{"reason":"Smoke test reversal"}'
Write-Output ("   reversal=" + $rev.reversal.reversalId)
$after = Wait-ForStatus $r1.utr 'REVERSED'
Write-Output ("   final status=" + $after.transaction.status)
Assert ($after.transaction.status -eq 'REVERSED') 'reversal completed via Kafka'

if ($failures -eq 0) { Write-Output 'ALL SMOKE TESTS PASSED.' }
else { Write-Output ("SMOKE TEST FAILED: " + $failures + " check(s) did not pass."); exit 1 }
