param(
    [int]$Port = 8088,
    [string]$Subdomain = 'harnessagent-fish2026',
    [int]$RetrySeconds = 45
)

$npx = (Get-Command npx.cmd -ErrorAction Stop).Source
$logDir = Join-Path $env:TEMP 'harnessagent-tunnel'
$logFile = Join-Path $logDir 'localtunnel-stable.log'
$attemptOut = Join-Path $logDir 'localtunnel-attempt.out.log'
$attemptErr = Join-Path $logDir 'localtunnel-attempt.err.log'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null

function Stop-ProcessTree([int]$RootId) {
    $children = Get-CimInstance Win32_Process -Filter "ParentProcessId = $RootId" -ErrorAction SilentlyContinue
    foreach ($child in $children) {
        Stop-ProcessTree -RootId $child.ProcessId
    }
    Stop-Process -Id $RootId -Force -ErrorAction SilentlyContinue
}

while ($true) {
    "[$(Get-Date -Format o)] requesting https://$Subdomain.loca.lt -> http://127.0.0.1:$Port" |
        Out-File -LiteralPath $logFile -Append -Encoding utf8

    $process = Start-Process -FilePath $npx `
        -ArgumentList @('-y', 'localtunnel', '--port', "$Port", '--local-host', '127.0.0.1', '--subdomain', $Subdomain) `
        -WindowStyle Hidden `
        -RedirectStandardOutput $attemptOut `
        -RedirectStandardError $attemptErr `
        -PassThru

    Start-Sleep -Seconds 10
    $output = (Get-Content -Raw -LiteralPath $attemptOut -ErrorAction SilentlyContinue) -replace "`0", ''

    if ($output -match [regex]::Escape("https://$Subdomain.loca.lt")) {
        "[$(Get-Date -Format o)] stable tunnel is active" |
            Out-File -LiteralPath $logFile -Append -Encoding utf8
        Wait-Process -Id $process.Id -ErrorAction SilentlyContinue
        "[$(Get-Date -Format o)] stable tunnel exited" |
            Out-File -LiteralPath $logFile -Append -Encoding utf8
        Start-Sleep -Seconds 5
        continue
    }

    "[$(Get-Date -Format o)] requested subdomain is still reserved; retrying in $RetrySeconds seconds" |
        Out-File -LiteralPath $logFile -Append -Encoding utf8
    Stop-ProcessTree -RootId $process.Id
    Start-Sleep -Seconds $RetrySeconds
}
