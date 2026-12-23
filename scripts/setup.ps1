param([string]$Database = 'campusride_demo_local', [int]$Port = 5432,
    [string]$PostgresBin = 'C:\Program Files\PostgreSQL\18\bin', [string]$Operator = 'postgres',
    [switch]$CreateDatabase)
. "$PSScriptRoot/common.ps1"

if ($Database -cnotmatch '^campusride_demo_[a-z0-9_]{1,47}$') { throw 'Use a dedicated campusride_demo_ database name of at most 63 characters.' }
if ($Port -lt 1 -or $Port -gt 65535) { throw 'Invalid PostgreSQL port.' }
if ((& (Get-Java) --version | Select-Object -First 1) -notmatch '^(openjdk|java) 21(\.| )') { throw 'Java 21 is required.' }
$nodeVersion = (& node.exe --version).TrimStart('v')
if ([version]$nodeVersion -lt [version]'24.0') { throw 'Node.js 24 or later is required.' }
Get-Command npm.cmd | Out-Null
Invoke-Checked (Join-Path $PostgresBin 'pg_isready.exe') @('-h', '127.0.0.1', '-p', "$Port")
if ($CreateDatabase) {
    $psql = Join-Path $PostgresBin 'psql.exe'
    $conn = @('-X', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', "$Port", '-U', $Operator)
    Invoke-Checked $psql ($conn + @('-d', 'postgres', '-c', "CREATE DATABASE $Database"))
    foreach ($phase in 'lifecycle-roles', 'schedule-writer', 'trip-writer') {
        Invoke-Checked $psql ($conn + @('-d', $Database, '-f', (Join-Path $repo "tools/database/bootstrap-local-$phase.sql")))
    }
    $missing = & $psql @conn -d $Database -Atc "SELECT rolname FROM pg_authid WHERE rolname IN ('campusride_runtime','campusride_migrator') AND rolpassword IS NULL"
    if ($LASTEXITCODE) { throw 'Could not check local role credentials.' }
    foreach ($role in $missing) { Invoke-Checked $psql ($conn + @('-d', $Database, '-c', "\password $role")) }
}
Assert-PortFree 8080
$runtimePassword = $env:CAMPUSRIDE_DB_PASSWORD
$migrationPassword = $env:CAMPUSRIDE_MIGRATION_PASSWORD
try {
    $env:CAMPUSRIDE_DB_PASSWORD = $null
    $env:CAMPUSRIDE_MIGRATION_PASSWORD = $null
    Push-Location $web
    try { Invoke-Checked 'npm.cmd' @('ci') } finally { Pop-Location }
    Push-Location $backend
    try { Invoke-Checked '.\mvnw.cmd' @('-B', '-DskipTests', 'package') } finally { Pop-Location }
} finally {
    $env:CAMPUSRIDE_DB_PASSWORD = $runtimePassword
    $env:CAMPUSRIDE_MIGRATION_PASSWORD = $migrationPassword
}
Set-LocalEnvironment
$server = Start-Backend
try {
    Wait-Health $server -BackendOnly
    Write-Host "Migrations applied and backend healthy for $Database."
} finally {
    if (!$server.HasExited) { Stop-Process -InputObject $server }
}
