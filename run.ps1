# Towns launcher (PowerShell)
#
# Usage:
#   .\run.ps1                # run the packaged jar (calls mvn package if needed)
#   .\run.ps1 -Source        # run from sources via mvn exec:java
#   .\run.ps1 -Build         # force a clean build first
#
# Requirements: JDK 21 in PATH or at $env:JAVA_HOME, Maven on PATH.
# Assets (data/graphics, data/audio) must live under src\.

[CmdletBinding()]
param(
    [switch]$Source,
    [switch]$Build
)

$ErrorActionPreference = 'Stop'
$repoRoot  = $PSScriptRoot
$jarPath   = Join-Path $repoRoot 'target\towns-15.0.0-SNAPSHOT.jar'
$natives   = Join-Path $repoRoot 'target\natives'
$srcDir    = Join-Path $repoRoot 'src'

# --- Locate Java 21 ----------------------------------------------------------
function Get-JavaMajor([string]$javaExe) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $out  = & $javaExe -version 2>&1
        $line = ($out | ForEach-Object { $_.ToString() } | Where-Object { $_ -match '"(\d+)' } | Select-Object -First 1)
        if ($line -match '"(\d+)') { return [int]$Matches[1] }
    } catch { }
    finally { $ErrorActionPreference = $prev }
    return 0
}

function Find-Java21 {
    $candidates = New-Object System.Collections.Generic.List[string]

    if ($env:JAVA_HOME) {
        $p = Join-Path $env:JAVA_HOME 'bin\java.exe'
        if (Test-Path $p) { $candidates.Add($p) }
    }
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) { $candidates.Add($cmd.Source) }

    # Common install locations (Oracle, Adoptium/Temurin, Microsoft, Liberica, Zulu)
    $roots = @(
        'C:\Program Files\Java',
        'C:\Program Files\Eclipse Adoptium',
        'C:\Program Files\Microsoft',
        'C:\Program Files\BellSoft',
        'C:\Program Files\Zulu'
    )
    foreach ($root in $roots) {
        if (Test-Path $root) {
            Get-ChildItem -Path $root -Directory -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -match 'jdk[-_]?(\d+)' -and [int]$Matches[1] -ge 21 } |
                ForEach-Object {
                    $p = Join-Path $_.FullName 'bin\java.exe'
                    if (Test-Path $p) { $candidates.Add($p) }
                }
        }
    }

    foreach ($c in $candidates) {
        if ((Get-JavaMajor $c) -ge 21) { return $c }
    }
    return $null
}

$java = Find-Java21
if (-not $java) {
    throw "JDK 21+ not found. Install it (e.g. https://adoptium.net) and either set JAVA_HOME or put java on PATH."
}
Write-Host "Using Java: $java" -ForegroundColor DarkGray

# --- Locate Maven (only needed for build) ------------------------------------
function Invoke-Build {
    $mvn = (Get-Command mvn -ErrorAction SilentlyContinue)
    if (-not $mvn) { throw "Maven not on PATH. See SETUP.md for installation." }
    Push-Location $repoRoot
    try {
        if ($Build) { & mvn clean package -DskipTests }
        else        { & mvn -q package    -DskipTests }
        if ($LASTEXITCODE -ne 0) { throw "Maven build failed (exit $LASTEXITCODE)." }
    } finally { Pop-Location }
}

# --- Sanity-check assets -----------------------------------------------------
function Test-Assets {
    $missing = @()
    if (-not (Test-Path (Join-Path $srcDir 'data\graphics'))) { $missing += 'data\graphics' }
    if (-not (Test-Path (Join-Path $srcDir 'data\audio')))    { $missing += 'data\audio' }
    if ($missing.Count -gt 0) {
        Write-Warning "Missing asset folder(s): $($missing -join ', ')"
        Write-Warning "The game will start but rendering will be broken. See SETUP.md section 2."
    }
}

# --- Run --------------------------------------------------------------------
Test-Assets

if ($Source) {
    $mvn = (Get-Command mvn -ErrorAction SilentlyContinue)
    if (-not $mvn) { throw "Maven not on PATH for -Source mode." }
    Push-Location $repoRoot
    try { & mvn exec:java } finally { Pop-Location }
    exit $LASTEXITCODE
}

if ($Build -or -not (Test-Path $jarPath)) { Invoke-Build }
if (-not (Test-Path $natives)) { Invoke-Build }

Push-Location $srcDir
try {
    & $java `
        "-Djava.library.path=$natives" `
        "-Dorg.lwjgl.librarypath=$natives" `
        "--enable-native-access=ALL-UNNAMED" `
        -jar $jarPath
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
