. "$PSScriptRoot/common.ps1"

if (!(Test-Path -LiteralPath $state)) { return }
foreach ($entry in (Get-Content -LiteralPath $state -Raw | ConvertFrom-Json)) {
    $process = Get-Process -Id $entry.id -ErrorAction SilentlyContinue
    if ($process -and [string]$process.StartTime.ToUniversalTime().Ticks -eq $entry.started) {
        Stop-Process -InputObject $process
    }
}
Remove-Item -LiteralPath $state
