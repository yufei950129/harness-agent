$ErrorActionPreference = 'SilentlyContinue'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$compose = Join-Path $root 'docker\opentalking-local-compose.yml'
& docker compose -f $compose down
if ($LASTEXITCODE -eq 0) {
  Write-Output 'OpenTalking Docker stopped'
} else {
  Write-Output 'OpenTalking Docker stop completed with warnings; inspect docker compose ps'
}
exit 0
