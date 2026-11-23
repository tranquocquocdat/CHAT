param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$stateDirectory = Join-Path $projectRoot '.local'
New-Item -ItemType Directory -Force -Path $stateDirectory | Out-Null
$node = (Get-Command node.exe -ErrorAction Stop).Source
$port = 8092
$probe = New-Object System.Net.Sockets.TcpClient
try {
    if ($probe.ConnectAsync('127.0.0.1', $port).Wait(200) -and $probe.Connected) {
        throw 'Port 8092 is in use; stop the current demo before starting.'
    }
} catch [System.AggregateException] { } finally { $probe.Dispose() }
$env:BANKING_BASE_URL = 'http://127.0.0.1:8092'
$env:BANKING_MOCK_PORT = '8092'
$env:BANKING_MOCK_HOST = '127.0.0.1'
if (-not $env:BANKING_MOCK_KEY) { $env:BANKING_MOCK_KEY = 'demo-banking-key' }
$bank = Start-Process -FilePath $node -ArgumentList @(('"' + "$projectRoot/banking-mock/server.mjs" + '"')) -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$stateDirectory/banking.log" -RedirectStandardError "$stateDirectory/banking.err.log"
try {
    $ready = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if ($bank.HasExited) { throw 'Banking mock exited; see .local/banking.err.log.' }
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri "$env:BANKING_BASE_URL/healthz" -TimeoutSec 1
            if ($response.StatusCode -eq 200) { $ready = $true; break }
        } catch { Start-Sleep -Milliseconds 100 }
    }
    if (-not $ready) { throw 'Banking mock did not become ready.' }
    & "$PSScriptRoot/start-local.ps1" -SkipBuild:$SkipBuild
    if ($LASTEXITCODE -and $LASTEXITCODE -ne 0) { throw 'Chat startup failed.' }
    $recordPath = Join-Path $stateDirectory 'processes.json'
    $record = Get-Content -LiteralPath $recordPath -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($record.root -ne $projectRoot) { throw 'Invalid demo process record.' }
    $record.processes = @($record.processes) + @(@{ id = $bank.Id; name = 'banking'; executable = $node })
    $record | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $recordPath -Encoding UTF8
    Write-Output 'Banking HTTP mock: http://127.0.0.1:8092/mock/banking/v1'
} catch {
    if (-not $bank.HasExited) { $bank.Kill() }
    throw
}
