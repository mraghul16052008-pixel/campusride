$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $repo 'backend'
$web = Join-Path $repo 'apps/student-web'
$run = Join-Path $repo 'work/windows'
$state = Join-Path $run 'processes.json'

function Invoke-Checked($program, [string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE) { throw "$program exited with code $LASTEXITCODE." }
}
function Set-LocalEnvironment {
    if ($Database -cnotmatch '^campusride_demo_[a-z0-9_]{1,47}$') { throw 'Use a dedicated campusride_demo_ database name of at most 63 characters.' }
    if ($Port -lt 1 -or $Port -gt 65535) { throw 'Invalid PostgreSQL port.' }
    $env:SPRING_PROFILES_ACTIVE = 'local'
    $env:CAMPUSRIDE_DB_URL = "jdbc:postgresql://127.0.0.1:$Port/$Database"
    $env:CAMPUSRIDE_DB_USER = 'campusride_runtime'
    $env:CAMPUSRIDE_MIGRATION_USER = 'campusride_migrator'
    $env:CAMPUSRIDE_COOKIE_SECURE = 'false'
    $env:CAMPUSRIDE_FRONTEND_ORIGIN = 'http://localhost:5173'
    $env:CAMPUSRIDE_OUTBOX_DIR = Join-Path $env:LOCALAPPDATA "CampusRide-$Port-$Database-outbox"
    if (!$env:CAMPUSRIDE_DB_PASSWORD) {
        $env:CAMPUSRIDE_DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Runtime DB password' -AsSecureString)).Password
    }
    if (!$env:CAMPUSRIDE_MIGRATION_PASSWORD) {
        $env:CAMPUSRIDE_MIGRATION_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Migration DB password' -AsSecureString)).Password
    }
}
function Get-Java {
    if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' }
    else { (Get-Command java.exe).Source }
}
function Start-Backend {
    New-Item -ItemType Directory -Path $run -Force | Out-Null
    Start-Process (Get-Java) -ArgumentList @('-jar', 'target/campusride-backend-0.0.1-SNAPSHOT.jar') -WorkingDirectory $backend -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $run 'backend.log') -RedirectStandardError (Join-Path $run 'backend-error.log')
}
function Assert-PortFree([int]$portNumber) {
    if (Get-NetTCPConnection -LocalPort $portNumber -State Listen -ErrorAction SilentlyContinue) { throw "Port $portNumber is in use." }
}
function Test-Health([switch]$BackendOnly) {
    try {
        if ((Invoke-RestMethod 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 3).status -ne 'UP') { return $false }
        if ($BackendOnly) { return $true }
        $response = Invoke-WebRequest 'http://localhost:5173/api/v1/system/status' -UseBasicParsing -TimeoutSec 3
        return ($response.StatusCode -eq 200 -and $response.Headers['Content-Type'] -match 'application/json')
    } catch { return $false }
}
function Wait-Health($process, [switch]$BackendOnly) {
    $deadline = (Get-Date).AddSeconds(90)
    do {
        if ($process.HasExited) { throw "Server exited. See logs in $run." }
        if (Test-Health -BackendOnly:$BackendOnly) { return }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $deadline)
    throw "Health check timed out. See logs in $run."
}
