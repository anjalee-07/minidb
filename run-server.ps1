# Builds (if needed) and starts the MiniDB HTTP API + static frontend on :8080
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
if (-not (Test-Path (Join-Path $root 'build\classes\minidb\server\ApiServer.class'))) {
    & (Join-Path $root 'build.ps1')
}
Write-Host "Open http://localhost:8080 in your browser (serves the built frontend in web/)." -ForegroundColor Cyan
java -cp (Join-Path $root 'build\classes') "-Dminidb.data=$($root)\data" "-Dminidb.web=$($root)\web" minidb.server.ApiServer
