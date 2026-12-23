# Run against a new temporary PostgreSQL cluster, isolated from installed databases.
param([Parameter(Mandatory)][string]$PostgresBin, [int]$Port = 55438, [switch]$WindowsSmoke)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$repo = Split-Path -Parent $PSScriptRoot
$windowsHost = $env:OS -eq 'Windows_NT'
$root = Join-Path ([IO.Path]::GetTempPath()) "campusride-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory $root | Out-Null
$data = Join-Path $root 'pgdata'
$pwFile = Join-Path $root 'operator-password'
$database = 'campusride_demo_223_b_fresh'
$operatorPassword = [guid]::NewGuid().ToString('N')
$runtimePassword = [guid]::NewGuid().ToString('N')
$migrationPassword = [guid]::NewGuid().ToString('N')
if ($env:GITHUB_ACTIONS -eq 'true') {
    foreach ($secret in $operatorPassword, $runtimePassword, $migrationPassword) { Write-Host "::add-mask::$secret" }
}
function Invoke-Pg([string]$name, [string[]]$arguments) {
    $binary = Join-Path $PostgresBin $name
    if ($windowsHost) { $binary += '.exe' }
    & $binary @arguments
    if ($LASTEXITCODE) { throw "$name exited with code $LASTEXITCODE." }
}
Set-Content -LiteralPath $pwFile -Value $operatorPassword -Encoding ascii
if (!$windowsHost) { & chmod 600 $pwFile }
try {
    Invoke-Pg 'initdb' @('-D', $data, '-U', 'postgres', '-A', 'scram-sha-256', "--pwfile=$pwFile", '--encoding=UTF8')
} finally { Remove-Item -LiteralPath $pwFile }
$options = "-h 127.0.0.1 -p $Port"
if (!$windowsHost) { $options += " -k '$root'" }
$serverLog = Join-Path $root 'postgres.log'
if ($windowsHost) {
    # Connect pg_ctl to files so a child postgres process cannot hold the shell's output pipe open.
    $startArguments = @('-D', ('"' + $data + '"'), '-l', ('"' + $serverLog + '"'),
        '-o', ('"' + $options + '"'), '-w', 'start')
    $controller = Start-Process (Join-Path $PostgresBin 'pg_ctl.exe') -ArgumentList $startArguments -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $root 'pg-start.log') -RedirectStandardError (Join-Path $root 'pg-start-error.log')
    if (!$controller.WaitForExit(30000) -or $controller.ExitCode) { throw "PostgreSQL did not start. See logs in $root." }
} else {
    Invoke-Pg 'pg_ctl' @('-D', $data, '-l', $serverLog, '-o', $options, '-w', 'start')
}
try {
    $env:PGPASSWORD = $operatorPassword
    $conn = @('-X', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', "$Port", '-U', 'postgres')
    foreach ($fixtureDb in $database, 'campusride_demo_223_b_upgrade') {
        Invoke-Pg 'psql' ($conn + @('-d', 'postgres', '-c', "CREATE DATABASE $fixtureDb"))
        foreach ($phase in 'lifecycle-roles', 'schedule-writer', 'trip-writer') {
            Invoke-Pg 'psql' ($conn + @('-d', $fixtureDb, '-f', (Join-Path $repo "tools/database/bootstrap-local-$phase.sql")))
        }
    }
    $psql = Join-Path $PostgresBin 'psql'
    if ($windowsHost) { $psql += '.exe' }
    "ALTER ROLE campusride_runtime PASSWORD '$runtimePassword'; ALTER ROLE campusride_migrator PASSWORD '$migrationPassword';" |
        & $psql @conn -d postgres -f -
    if ($LASTEXITCODE) { throw 'Could not configure the temporary database roles.' }
    $env:SPRING_PROFILES_ACTIVE = 'local'
    $env:CAMPUSRIDE_DB_URL = "jdbc:postgresql://127.0.0.1:$Port/$database"
    $env:CAMPUSRIDE_DB_USER = 'campusride_runtime'
    $env:CAMPUSRIDE_DB_PASSWORD = $runtimePassword
    $env:CAMPUSRIDE_MIGRATION_USER = 'campusride_migrator'
    $env:CAMPUSRIDE_MIGRATION_PASSWORD = $migrationPassword
    $env:CAMPUSRIDE_OUTBOX_DIR = Join-Path $root 'outbox'
    $env:CAMPUSRIDE_COOKIE_SECURE = 'false'
    if ($WindowsSmoke) {
        if (!$windowsHost) { throw '-WindowsSmoke requires Windows.' }
        Remove-Item Env:PGPASSWORD
        $shell = (Get-Process -Id $PID).Path
        & $shell -NoProfile -File (Join-Path $PSScriptRoot 'setup.ps1') -Database $database -Port $Port -PostgresBin $PostgresBin
        if ($LASTEXITCODE) { throw 'Windows setup failed.' }
        & (Join-Path $PSScriptRoot 'start.ps1') -Database $database -Port $Port -NoBrowser
        try {
            & (Join-Path $PSScriptRoot 'health-check.ps1')
            Push-Location (Join-Path $repo 'apps/student-web')
            try {
                & npm.cmd run test:e2e
                if ($LASTEXITCODE) { throw 'Chrome end-to-end tests failed.' }
            } finally { Pop-Location }
        } finally {
            & (Join-Path $PSScriptRoot 'stop.ps1')
        }
        $env:CAMPUSRIDE_DB_PASSWORD = $runtimePassword
        $env:CAMPUSRIDE_MIGRATION_PASSWORD = $migrationPassword
        $env:PGPASSWORD = $operatorPassword
    }
    # The documented concurrency fixtures need this setting on the isolated migrator only.
    Invoke-Pg 'psql' ($conn + @('-d', 'postgres', '-c', 'GRANT SET ON PARAMETER deadlock_timeout TO campusride_migrator'))
    Remove-Item Env:PGPASSWORD
    Push-Location (Join-Path $repo 'backend')
    try {
        if ($windowsHost) { & .\mvnw.cmd -B test } else { & bash ./mvnw -B test }
        if ($LASTEXITCODE) { throw 'Backend tests failed.' }
    } finally {
        Pop-Location
        $env:PGPASSWORD = $operatorPassword
        Invoke-Pg 'psql' ($conn + @('-d', 'postgres', '-c', 'REVOKE SET ON PARAMETER deadlock_timeout FROM campusride_migrator'))
        Remove-Item Env:PGPASSWORD
    }
} finally {
    Invoke-Pg 'pg_ctl' @('-D', $data, '-m', 'fast', '-w', 'stop')
}
