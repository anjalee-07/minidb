# Builds (if needed) and starts the interactive SQL shell
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
if (-not (Test-Path (Join-Path $root 'build\classes\minidb\engine\Repl.class'))) {
    & (Join-Path $root 'build.ps1')
}
java -cp (Join-Path $root 'build\classes') minidb.engine.Repl (Join-Path $root 'data')
