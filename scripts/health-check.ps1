. "$PSScriptRoot/common.ps1"

if (!(Test-Health)) { throw 'CampusRide backend or frontend API proxy is unavailable.' }
Write-Host 'CampusRide backend and frontend API proxy are healthy.'
