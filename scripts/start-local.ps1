param([ValidateRange(1,2147483647)][int]$AiTimeoutMs, [switch]$SkipBuild, [ValidateSet('sacompay','legacy')][string]$FixtureDataset = 'sacompay')
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$stateDirectory = Join-Path $projectRoot '.local'
New-Item -ItemType Directory -Force -Path $stateDirectory | Out-Null
$javaExecutable = (Get-Command java.exe -ErrorAction Stop).Source
$nodeExecutable = (Get-Command node.exe -ErrorAction Stop).Source
$env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $javaExecutable)
$aiSettings = @{}
$remoteConfig = Join-Path $stateDirectory 'ai-remote.env'
if (Test-Path -LiteralPath $remoteConfig) {
    foreach ($line in (Get-Content -LiteralPath $remoteConfig -Encoding UTF8)) {
        if ($line -match '^\s*(AI_BASE_URL|AI_INTERNAL_KEY)=(.*)$') { $aiSettings[$Matches[1]] = $Matches[2].Trim() }
    }
}
if (-not $env:AI_BASE_URL -and $aiSettings['AI_BASE_URL']) { $env:AI_BASE_URL = $aiSettings['AI_BASE_URL'] }
if (-not $env:AI_INTERNAL_KEY) { $env:AI_INTERNAL_KEY = $aiSettings['AI_INTERNAL_KEY'] }
# Provider selection, endpoints and validation belong to chat.ai in application.yml.
$env:VITE_CHAT_MODE = 'local'
$demoPorts = @(8080, 5173)
foreach ($port in $demoPorts) {
    $portClient = New-Object System.Net.Sockets.TcpClient
    try {
        if ($portClient.ConnectAsync('127.0.0.1', $port).Wait(200) -and $portClient.Connected) {
            throw "Port $port is already in use. Stop the existing demo with scripts/stop-local.ps1 or use the individual commands in README."
        }
    } catch [System.AggregateException] {
        # A refused connection means this local port is free.
    } finally { $portClient.Dispose() }
}
function Invoke-LocalCommand([string]$Directory, [string]$Executable, [string[]]$Arguments) {
    Push-Location $Directory
    try { & $Executable @Arguments; if ($LASTEXITCODE -ne 0) { throw "Command failed: $Executable $Arguments" } }
    finally { Pop-Location }
}
if (-not (Test-Path "$projectRoot/frontend/node_modules/vite")) { Invoke-LocalCommand "$projectRoot/frontend" 'npm.cmd' @('ci','--no-audit','--no-fund') }
if (-not $SkipBuild) {
    & "$PSScriptRoot/mvn.ps1" test-compile dependency:build-classpath '-Dmdep.includeScope=test' "-Dmdep.outputFile=$stateDirectory/test-runtime-classpath.txt"
    if ($LASTEXITCODE -ne 0) { throw 'Backend build or tests failed.' }
}
$classpathFile = Join-Path $stateDirectory 'test-runtime-classpath.txt'
if (-not (Test-Path $classpathFile)) { throw 'Test classpath missing. Run this script without -SkipBuild.' }
$testClasses = Join-Path $projectRoot 'sacompay-chat-service/target/test-classes'
$mainClasses = Join-Path $projectRoot 'sacompay-chat-service/target/classes'
$testClasspath = "$testClasses;$mainClasses;" + (Get-Content -LiteralPath $classpathFile -Raw).Trim()
if ($PSBoundParameters.ContainsKey('AiTimeoutMs')) { $env:AI_TIMEOUT_MS = "$AiTimeoutMs" }
$env:DEMO_FIXTURE_DATASET = $FixtureDataset
$dbFile = (Join-Path $stateDirectory 'chat').Replace('\','/')
$env:LOCAL_DB_URL = "jdbc:h2:file:$dbFile;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_ON_EXIT=FALSE"
$env:SPRING_DATASOURCE_URL = $env:LOCAL_DB_URL
$startedProcesses = @()
try {
    $chat = Start-Process -FilePath $javaExecutable -ArgumentList @('-cp', ('"' + $testClasspath + '"'), 'io.marketplace.services.chat.ChatApplication', '--spring.profiles.active=local', '--server.address=127.0.0.1', '--debug=false') -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$stateDirectory/chat.log" -RedirectStandardError "$stateDirectory/chat.err.log"
    $startedProcesses += @{ id = $chat.Id; name = 'chat'; executable = $javaExecutable }
    $web = Start-Process -FilePath $nodeExecutable -ArgumentList @(('"' + "$projectRoot/frontend/node_modules/vite/bin/vite.js" + '"'), '--host', '127.0.0.1', '--port', '5173', '--strictPort') -WorkingDirectory "$projectRoot/frontend" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$stateDirectory/web.log" -RedirectStandardError "$stateDirectory/web.err.log"
    $startedProcesses += @{ id = $web.Id; name = 'web'; executable = $nodeExecutable }
    @{ root = $projectRoot; processes = $startedProcesses } | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath "$stateDirectory/processes.json" -Encoding UTF8
    Write-Output 'Local demo starting: http://127.0.0.1:5173 (H2 + DB turn coordination).'
    Write-Output "Business fixture dataset: $FixtureDataset"
    Write-Output 'AI configuration: chat.ai in application.yml (Azure only).'
    Write-Output 'Logs: .local/chat.log, .local/web.log'
    Write-Output 'Verify after Java is ready: node scripts/remote-ai-smoke.mjs'
    Write-Output 'Stop: powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1'
} catch {
    foreach ($entry in $startedProcesses) {
        try { [System.Diagnostics.Process]::GetProcessById([int]$entry.id).Kill() } catch { Write-Warning "Could not stop demo PID $($entry.id); see .local logs." }
    }
    throw
}
