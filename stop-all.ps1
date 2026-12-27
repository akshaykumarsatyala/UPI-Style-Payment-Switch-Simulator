<# Stops the Spring Boot app, Kafka and PostgreSQL started by start-all.ps1 #>
$ErrorActionPreference = 'SilentlyContinue'
$ROOT = $PSScriptRoot
$LOGS = Join-Path $ROOT 'logs'
$TOOLS = Join-Path $ROOT 'tools'
$env:PATH = "$TOOLS\postgresql\bin;$env:PATH"

foreach ($name in @('app.pid', 'kafka.pid')) {
  $file = Join-Path $LOGS $name
  if (Test-Path $file) {
    $pidValue = (Get-Content $file | Select-Object -First 1).Trim()
    $proc = Get-Process -Id $pidValue -ErrorAction SilentlyContinue
    if ($proc) {
      Write-Output "Stopping $name (PID $pidValue)..."
      Stop-Process -Id $pidValue -Force
    }
    Remove-Item $file -Force
  }
}

$pgdata = Join-Path $TOOLS 'pgdata'
if (Test-Path (Join-Path $pgdata 'PG_VERSION')) {
  Write-Output 'Stopping PostgreSQL...'
  & (Join-Path $TOOLS 'postgresql\bin\pg_ctl.exe') -D $pgdata -m fast stop
}
Write-Output 'All services stopped.'
