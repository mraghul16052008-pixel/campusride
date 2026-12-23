param([string]$Database = 'campusride_demo_223_b_fresh', [int]$Port = 5432)
. "$PSScriptRoot/common.ps1"

if ($Database -cne 'campusride_demo_223_b_fresh') { throw 'The trip migration suite requires the isolated campusride_demo_223_b_fresh and campusride_demo_223_b_upgrade fixture databases. Use verify-postgres.ps1 to create them.' }
Set-LocalEnvironment
Push-Location $backend
try { Invoke-Checked '.\mvnw.cmd' @('-B', 'test') } finally { Pop-Location }
Remove-Item Env:CAMPUSRIDE_DB_PASSWORD, Env:CAMPUSRIDE_MIGRATION_PASSWORD
Push-Location $web
try {
    Invoke-Checked 'npm.cmd' @('run', 'lint')
    Invoke-Checked 'npm.cmd' @('run', 'build')
    Invoke-Checked 'npm.cmd' @('test')
} finally { Pop-Location }
