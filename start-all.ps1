<#
  UPI-Style Payment Switch Simulator - One-command localhost startup
  Starts portable PostgreSQL (5433), Kafka KRaft (9092) and Spring Boot (8080).
#>
$ErrorActionPreference = 'Stop'
$ROOT = $PSScriptRoot
$TOOLS = Join-Path $ROOT 'tools'
$LOGS = Join-Path $ROOT 'logs'
New-Item -ItemType Directory -Force -Path $LOGS | Out-Null

# 8.3 short path keeps spaces out of native command-line arguments (PostgreSQL / Kafka / Java)
$fso = New-Object -ComObject Scripting.FileSystemObject
$SHORT = $fso.GetFolder($ROOT).ShortPath
$SHORT_TOOLS = Join-Path $SHORT 'tools'
$env:JAVA_HOME = Join-Path $SHORT_TOOLS 'jdk-21'
$env:PATH = "$env:JAVA_HOME\bin;$SHORT_TOOLS\maven\bin;$SHORT_TOOLS\postgresql\bin;$SHORT_TOOLS\kafka\bin;$SHORT_TOOLS\kafka\bin\windows;$env:PATH"
Write-Output "Root : $ROOT"
Write-Output "Short: $SHORT"

function Q([string]$p) { return '"' + $p + '"' }

function Test-Port([int]$port) {
  try {
    $c = New-Object System.Net.Sockets.TcpClient
    $c.Connect('127.0.0.1', $port)
    $c.Close()
    return $true
  } catch { return $false }
}

function Wait-Port([int]$port, [int]$timeoutSec, [string]$name) {
  for ($i = 0; $i -lt $timeoutSec; $i++) {
    if (Test-Port $port) { Write-Output "$name ready on port $port"; return }
    Start-Sleep -Seconds 1
  }
  throw "$name did not start on port $port within ${timeoutSec}s; check $LOGS"
}

# -----------------------------------------------------------------------------
# 1. PostgreSQL (portable EDB binaries, data in tools\pgdata)
# -----------------------------------------------------------------------------
$PG_EXE = Join-Path $SHORT_TOOLS 'postgresql\bin'
$PGDATA = Join-Path $SHORT_TOOLS 'pgdata'
if (-not (Test-Path (Join-Path $PGDATA 'PG_VERSION'))) {
  Write-Output 'Initializing PostgreSQL data directory...'
  & (Join-Path $PG_EXE 'initdb.exe') -D $PGDATA -U upi_admin --auth=trust -E UTF8 | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'initdb failed' }
}
if (-not (Test-Port 5433)) {
  Write-Output 'Starting PostgreSQL on 127.0.0.1:5433...'
  $pg = Start-Process -FilePath (Join-Path $PG_EXE 'postgres.exe') `
    -ArgumentList @('-D', (Q $PGDATA), '-p', '5433', '-h', '127.0.0.1') `
    -RedirectStandardOutput (Join-Path $LOGS 'postgres.log') `
    -RedirectStandardError (Join-Path $LOGS 'postgres-error.log') `
    -WindowStyle Hidden -PassThru
  Set-Content -Path (Join-Path $LOGS 'postgres.pid') -Value $pg.Id
  Wait-Port 5433 30 'PostgreSQL'
}
$pgReady = $false
$prevEap = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
  for ($i = 0; $i -lt 30; $i++) {
    & (Join-Path $PG_EXE 'pg_isready.exe') -h 127.0.0.1 -p 5433 -U upi_admin -d postgres *> $null
    if ($LASTEXITCODE -eq 0) { $pgReady = $true; break }
    Start-Sleep -Seconds 1
  }
} finally {
  $ErrorActionPreference = $prevEap
}
if (-not $pgReady) { throw "PostgreSQL did not finish starting on port 5433 within 30s; check $LOGS" }
$prevEap = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
  $dbExists = (& (Join-Path $PG_EXE 'psql.exe') -h 127.0.0.1 -p 5433 -U upi_admin -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname='upi_switch'" 2>$null) | Out-String
} finally {
  $ErrorActionPreference = $prevEap
}
if ($dbExists.Trim() -ne '1') {
  Write-Output 'Creating database upi_switch...'
  & (Join-Path $PG_EXE 'createdb.exe') -h 127.0.0.1 -p 5433 -U upi_admin upi_switch
}

# -----------------------------------------------------------------------------
# 2. Kafka KRaft (no ZooKeeper, data in tools\kafka-data)
# -----------------------------------------------------------------------------
$KAFKA_CFG = Join-Path $SHORT_TOOLS 'kafka\config\kraft\local-server.properties'
$KAFKA_DATA = (Join-Path $SHORT_TOOLS 'kafka-data').Replace('\', '/')
@"
process.roles=broker,controller
node.id=1
controller.quorum.voters=1@127.0.0.1:9093
listeners=PLAINTEXT://127.0.0.1:9092,CONTROLLER://127.0.0.1:9093
inter.broker.listener.name=PLAINTEXT
advertised.listeners=PLAINTEXT://127.0.0.1:9092
controller.listener.names=CONTROLLER
listener.security.protocol.map=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT
log.dirs=$KAFKA_DATA
num.partitions=3
offsets.topic.replication.factor=1
transaction.state.log.replication.factor=1
transaction.state.log.min.isr=1
group.initial.rebalance.delay.ms=0
auto.create.topics.enable=true
"@ | Set-Content -Path $KAFKA_CFG -Encoding ascii

$KAFKA_CP = Join-Path $SHORT_TOOLS 'kafka\libs\*'
if (-not (Test-Path (Join-Path $TOOLS 'kafka-data\meta.properties'))) {
  Write-Output 'Formatting Kafka KRaft storage...'
  $clusterId = (& "$env:JAVA_HOME\bin\java.exe" -cp $KAFKA_CP kafka.tools.StorageTool random-uuid).Trim()
  & "$env:JAVA_HOME\bin\java.exe" -cp $KAFKA_CP kafka.tools.StorageTool format -t $clusterId -c $KAFKA_CFG | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'Kafka storage format failed' }
}
if (-not (Test-Port 9092)) {
  Write-Output 'Starting Kafka KRaft on 127.0.0.1:9092...'
  $kafka = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
    -ArgumentList @('-cp', (Q $KAFKA_CP), 'kafka.Kafka', (Q $KAFKA_CFG)) `
    -RedirectStandardOutput (Join-Path $LOGS 'kafka.log') `
    -RedirectStandardError (Join-Path $LOGS 'kafka-error.log') `
    -WindowStyle Hidden -PassThru
  Set-Content -Path (Join-Path $LOGS 'kafka.pid') -Value $kafka.Id
  Wait-Port 9092 45 'Kafka'
}

# -----------------------------------------------------------------------------
# 3. Spring Boot application
# -----------------------------------------------------------------------------
$APP_DIR = Join-Path $ROOT 'upi-switch-springboot'
$SHORT_APP_DIR = Join-Path $SHORT 'upi-switch-springboot'
$JAR = Join-Path $SHORT_APP_DIR 'target\upi-payment-switch-simulator-1.0.0.jar'
if (-not (Test-Path $JAR)) {
  Write-Output 'Building Spring Boot application with Maven (first run downloads dependencies)...'
  Push-Location $APP_DIR
  try {
    & (Join-Path $SHORT_TOOLS 'maven\bin\mvn.cmd') -B -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'Maven build failed; see output above' }
  } finally { Pop-Location }
}

if (-not (Test-Port 8080)) {
  Write-Output 'Starting UPI Payment Switch Simulator on http://localhost:8080 ...'
  $app = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
    -ArgumentList @('-jar', (Q $JAR)) `
    -WorkingDirectory $APP_DIR `
    -RedirectStandardOutput (Join-Path $LOGS 'app.log') `
    -RedirectStandardError (Join-Path $LOGS 'app-error.log') `
    -WindowStyle Hidden -PassThru
  Set-Content -Path (Join-Path $LOGS 'app.pid') -Value $app.Id
}

for ($i = 0; $i -lt 60; $i++) {
  try {
    $h = Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/health' -TimeoutSec 2
    if ($h.status -eq 'UP') {
      Write-Output ''
      Write-Output '===================================================================='
      Write-Output ' UPI-Style Payment Switch Simulator is LIVE'
      Write-Output ' Dashboard : http://localhost:8080'
      Write-Output ' Health API: http://localhost:8080/api/v1/health'
      Write-Output ' PostgreSQL: localhost:5433 / upi_switch (user: upi_admin)'
      Write-Output ' Kafka     : localhost:9092 (6 upi.* topics)'
      Write-Output (' Logs      : ' + $LOGS)
      Write-Output '===================================================================='
      exit 0
    }
  } catch { Start-Sleep -Seconds 1 }
}
throw 'Application did not become healthy; inspect logs\app.log and logs\app-error.log'
