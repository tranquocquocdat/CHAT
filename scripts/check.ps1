param([switch]$SkipBackend)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
function Invoke-ProjectCheck([string]$Directory, [string]$Executable, [string[]]$Arguments) {
    Push-Location $Directory
    try {
        & $Executable @Arguments
        if ($LASTEXITCODE -ne 0) { throw "Check failed: $Executable $Arguments (exit $LASTEXITCODE)" }
    } finally { Pop-Location }
}
if (-not $SkipBackend) {
    & "$PSScriptRoot/mvn.ps1" test
    if ($LASTEXITCODE -ne 0) { throw 'Backend tests failed.' }
}
Invoke-ProjectCheck $projectRoot 'node' @('--test','scripts/runtime-config.test.mjs','scripts/project-layout.test.mjs','banking-mock/test/server.test.mjs')
Invoke-ProjectCheck "$projectRoot/frontend" 'npm.cmd' @('test')
Invoke-ProjectCheck "$projectRoot/frontend" 'npm.cmd' @('run','build')
