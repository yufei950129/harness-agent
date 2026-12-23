param(
  [string]$Distro = 'HarnessAgent',
  [string]$ModelPath = '/mnt/d/gitee/.models/fun-asr-nano'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$work = Join-Path $root '.work'
New-Item -ItemType Directory -Path $work -Force | Out-Null

$token = ''
$envFile = Join-Path $root '.env'
if (Test-Path $envFile) {
  Get-Content $envFile | ForEach-Object {
    if ($_ -match '^\s*ASR_SERVICE_TOKEN\s*=\s*(.*)$') {
      $token = $Matches[1].Trim().Trim('"')
    }
  }
}
if ($token) { $env:ASR_SERVICE_TOKEN = $token }
$env:ASR_MODEL_PATH = $ModelPath

$flags = @('ASR_SERVICE_TOKEN/u', 'ASR_MODEL_PATH/u')
if ($env:WSLENV) {
  $flags = @($env:WSLENV -split ':') + $flags | Select-Object -Unique
}
$env:WSLENV = $flags -join ':'

# 同一块 GPU 的本地模式只运行一个语音服务，避免 Docker CPU 容器占用 8001。
$container = docker ps -q --filter 'name=^/harnessagent-fun-asr-nano-1$' 2>$null
if ($container) { docker stop harnessagent-fun-asr-nano-1 | Out-Null }

$out = Join-Path $work 'fun-asr-gpu.log'
$err = Join-Path $work 'fun-asr-gpu.err.log'
$process = Start-Process -FilePath 'wsl.exe' `
  -ArgumentList @('-d', $Distro, '--', 'sh', '/mnt/d/gitee/HarnessAgent/services/fun-asr-nano/start-wsl-gpu.sh') `
  -WindowStyle Hidden -RedirectStandardOutput $out -RedirectStandardError $err -PassThru
Set-Content -LiteralPath (Join-Path $work 'fun-asr-gpu-wsl.pid') -Value $process.Id

$health = $null
for ($i = 0; $i -lt 35; $i += 1) {
  try {
    $health = Invoke-RestMethod 'http://127.0.0.1:8002/health' -TimeoutSec 3
    if ($health.status -eq 'ok') { break }
  } catch {
    Start-Sleep -Seconds 2
  }
}
if (-not $health -or $health.status -ne 'ok') {
  throw 'Fun-ASR-Nano GPU 服务未就绪，请查看 .work/fun-asr-gpu.err.log'
}
if ($health.device -ne 'cuda') {
  throw "Fun-ASR-Nano 未运行在 GPU 上：device=$($health.device)"
}
Write-Output "Fun-ASR-Nano GPU ready: device=$($health.device), dtype=$($health.dtype)"
