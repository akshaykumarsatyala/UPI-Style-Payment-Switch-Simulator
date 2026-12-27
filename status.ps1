$ROOT = $PSScriptRoot
function Check-Port($port, $name) {
  $ok = $false
  try { $c = New-Object System.Net.Sockets.TcpClient; $c.Connect('127.0.0.1', $port); $c.Close(); $ok = $true } catch {}
  Write-Output ("{0,-14} port {1,-5} {2}" -f $name, $port, ($(if ($ok) { 'UP' } else { 'DOWN' })))
}
Check-Port 5433 'PostgreSQL'
Check-Port 9092 'Kafka'
Check-Port 8080 'Spring Boot'
try {
  $h = Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/health' -TimeoutSec 3
  Write-Output ("Health         : " + $h.status + " | transactions=" + $h.transactions)
} catch { Write-Output 'Health         : unreachable' }
