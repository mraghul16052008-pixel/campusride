param([string]$Database = 'campusride_demo_local', [int]$Port = 5432, [switch]$NoBrowser)
. "$PSScriptRoot/common.ps1"

if (Test-Path -LiteralPath $state) { throw 'Run scripts/stop.ps1 before starting another instance.' }
Assert-PortFree 8080
Assert-PortFree 5173
Set-LocalEnvironment
$node = (Get-Command node.exe).Source
$chrome = @($env:ProgramFiles, $env:LOCALAPPDATA, [Environment]::GetEnvironmentVariable('ProgramFiles(x86)')) |
    Where-Object { $_ } | ForEach-Object { Join-Path $_ 'Google/Chrome/Application/chrome.exe' } |
    Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (!$NoBrowser -and !$chrome) { throw 'Install Google Chrome or use -NoBrowser.' }

$processes = @()
try {
    $server = Start-Backend
    $processes += $server
    Wait-Health $server -BackendOnly
    Remove-Item Env:CAMPUSRIDE_DB_PASSWORD, Env:CAMPUSRIDE_MIGRATION_PASSWORD
    $frontend = Start-Process $node -ArgumentList @('node_modules/vite/bin/vite.js', '--host', 'localhost', '--port', '5173', '--strictPort') -WorkingDirectory $web -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $run 'frontend.log') -RedirectStandardError (Join-Path $run 'frontend-error.log')
    $processes += $frontend
    Wait-Health $frontend
    $processes | ForEach-Object { @{ id = $_.Id; started = [string]$_.StartTime.ToUniversalTime().Ticks } } |
        ConvertTo-Json | Set-Content -LiteralPath $state
    if (!$NoBrowser) {
        Start-Process $chrome -ArgumentList 'http://localhost:5173' -RedirectStandardOutput (Join-Path $run 'chrome.log') -RedirectStandardError (Join-Path $run 'chrome-error.log')
    }
    Write-Host 'CampusRide is ready at http://localhost:5173.'
} catch {
    $processes | Where-Object { !$_.HasExited } | Stop-Process
    if (Test-Path -LiteralPath $state) { Remove-Item -LiteralPath $state }
    throw
}
