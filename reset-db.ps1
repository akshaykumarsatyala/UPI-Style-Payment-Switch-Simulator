<# Restores the pristine seeded dataset (48 transactions) and restarts Spring Boot. #>
$ErrorActionPreference = 'Stop'
$ROOT = $PSScriptRoot
$LOGS = Join-Path $ROOT 'logs'
$fso = New-Object -ComObject Scripting.FileSystemObject
$SHORT = $fso.GetFolder($ROOT).ShortPath
$env:JAVA_HOME = Join-Path $SHORT 'tools\jdk-21'

# 1. Stop only the Spring Boot app (PostgreSQL + Kafka stay up)
$appPidFile = Join-Path $LOGS 'app.pid'
if (Test-Path $appPidFile) {
  $pidValue = (Get-Content $appPidFile | Select-Object -First 1).Trim()
  $proc = Get-Process -Id $pidValue -ErrorAction SilentlyContinue
  if ($proc) { Stop-Process -Id $pidValue -Force; $proc.WaitForExit(15000) | Out-Null }
  Remove-Item $appPidFile -Force
}

# 2. Drop and recreate schema, then load schema + deterministic seed
$psql = Join-Path $SHORT 'tools\postgresql\bin\psql.exe'
$schema = Join-Path $SHORT 'database\01-schema.sql'
$seed = Join-Path $SHORT 'database\02-seed.sql'
& $psql -h 127.0.0.1 -p 5433 -U upi_admin -d upi_switch -v ON_ERROR_STOP=1 -c 'DROP SCHEMA public CASCADE; CREATE SCHEMA public;'
if ($LASTEXITCODE -ne 0) { throw 'Database reset failed' }
& $psql -h 127.0.0.1 -p 5433 -U upi_admin -d upi_switch -v ON_ERROR_STOP=1 -f $schema -f $seed | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Schema/seed reload failed' }
Write-Output 'Pristine seed dataset restored.'

# 3. Restart Spring Boot
$jar = Join-Path $SHORT 'upi-switch-springboot\target\upi-payment-switch-simulator-1.0.0.jar'
$app = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
  -ArgumentList @('-jar', ('"' + $jar + '"')) `
  -WorkingDirectory (Join-Path $ROOT 'upi-switch-springboot') `
  -RedirectStandardOutput (Join-Path $LOGS 'app.log') `
  -RedirectStandardError (Join-Path $LOGS 'app-error.log') `
  -WindowStyle Hidden -PassThru
Set-Content -Path $appPidFile -Value $app.Id

for ($i = 0; $i -lt 60; $i++) {
  try {
    $h = Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/health' -TimeoutSec 2
    if ($h.status -eq 'UP') {
      Write-Output ('Health: UP | transactions=' + $h.transactions)
      exit 0
    }
  } catch { Start-Sleep -Seconds 1 }
}
throw 'Application did not become healthy after database reset; inspect logs\app.log'
