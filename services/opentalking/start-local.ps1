param(
  [int]$TimeoutSeconds = 120
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$compose = Join-Path $root 'docker\opentalking-local-compose.yml'

if (-not $env:OPENTALKING_TURN_EXTERNAL_IP) {
  $address = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' -and $_.InterfaceAlias -notlike 'vEthernet*' } |
    Sort-Object InterfaceMetric |
    Select-Object -First 1
  if ($address) {
    $env:OPENTALKING_TURN_EXTERNAL_IP = $address.IPAddress
  }
}

& docker compose -f $compose up -d
if ($LASTEXITCODE -ne 0) {
  throw 'OpenTalking Docker Compose failed to start; check Docker Desktop and NVIDIA GPU status'
}

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
do {
  try {
    $health = Invoke-RestMethod 'http://127.0.0.1:8210/health' -TimeoutSec 3
    $models = Invoke-RestMethod 'http://127.0.0.1:8210/models' -TimeoutSec 10
    $quicktalk = $models.statuses | Where-Object { $_.id -eq 'quicktalk' } | Select-Object -First 1
    if ($health.status -eq 'ok' -and $quicktalk.connected) {
      Write-Output 'OpenTalking QuickTalk Docker ready: http://127.0.0.1:8210'
      exit 0
    }
  } catch {
    Start-Sleep -Seconds 2
  }
} while ((Get-Date) -lt $deadline)

throw "OpenTalking was not ready within $TimeoutSeconds seconds; run: docker logs harness-opentalking-local"
