param([string]$Distro = 'HarnessAgent')

$ErrorActionPreference = 'SilentlyContinue'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$script = @'
import glob, os, signal
for path in glob.glob('/proc/[0-9]*'):
    pid = path.rsplit('/', 1)[1]
    if not pid.isdigit() or int(pid) in (os.getpid(), os.getppid()):
        continue
    try:
        command = open(path + '/cmdline', 'rb').read()
    except OSError:
        continue
    if b'/opt/fun-asr-venv' in command and b'app:app' in command:
        os.kill(int(pid), signal.SIGTERM)
'@
$encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($script))
wsl -d $Distro -- sh -c "echo $encoded | base64 -d | python"
$pidFile = Join-Path $root '.work\fun-asr-gpu-wsl.pid'
if (Test-Path $pidFile) {
  $processId = Get-Content $pidFile | Select-Object -First 1
  if ($processId -match '^\d+$') { Stop-Process -Id ([int]$processId) -Force }
  Remove-Item -LiteralPath $pidFile -Force
}
Write-Output 'Fun-ASR-Nano WSL GPU stopped'
