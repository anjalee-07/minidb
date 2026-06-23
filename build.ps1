# Compiles the Java engine into build/classes
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$out = Join-Path $root 'build\classes'
New-Item -ItemType Directory -Force $out | Out-Null
$files = Get-ChildItem -Recurse (Join-Path $root 'src\main\java') -Filter *.java | ForEach-Object { $_.FullName }
javac -d $out -encoding UTF-8 $files
if ($LASTEXITCODE -ne 0) { throw "compilation failed" }
Write-Host "Compiled engine -> build\classes" -ForegroundColor Green
