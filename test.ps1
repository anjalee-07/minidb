# Compiles and runs the JUnit 5 test suite
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
& (Join-Path $root 'build.ps1')

$junit = Join-Path $root 'lib\junit.jar'
if (-not (Test-Path $junit)) {
    Write-Host "Downloading JUnit console standalone..." -ForegroundColor Yellow
    $url = 'https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.10.2/junit-platform-console-standalone-1.10.2.jar'
    Invoke-WebRequest -Uri $url -OutFile $junit
}

$testOut = Join-Path $root 'build\test'
New-Item -ItemType Directory -Force $testOut | Out-Null
$classes = Join-Path $root 'build\classes'
$tests = Get-ChildItem -Recurse (Join-Path $root 'src\test\java') -Filter *.java | ForEach-Object { $_.FullName }
javac -d $testOut -cp "$classes;$junit" -encoding UTF-8 $tests
if ($LASTEXITCODE -ne 0) { throw "test compilation failed" }

Push-Location $root
java -jar $junit execute -cp "$classes;$testOut" --scan-classpath --details=tree
Pop-Location
