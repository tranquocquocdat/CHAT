$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$stateFile = Join-Path $projectRoot '.local/processes.json'
if (-not (Test-Path -LiteralPath $stateFile)) { Write-Output 'No local demo process record found.'; exit 0 }
$record = Get-Content -LiteralPath $stateFile -Raw -Encoding UTF8 | ConvertFrom-Json
if ($record.root -ne $projectRoot) { throw 'Process record belongs to another workspace.' }
foreach ($entry in $record.processes) {
    $processInfo = Get-CimInstance Win32_Process -Filter "ProcessId = $([int]$entry.id)" -ErrorAction Stop
    if ($null -eq $processInfo) { continue }
    if ($processInfo.ExecutablePath -ne $entry.executable -or $processInfo.CommandLine -notlike "*$projectRoot*") {
        throw "Process $($entry.id) no longer matches this demo; refusing to stop it."
    }
    $ownedProcessHandle = [System.Diagnostics.Process]::GetProcessById([int]$entry.id)
    $ownedProcessHandle.Kill()
    $ownedProcessHandle.WaitForExit(5000) | Out-Null
    Write-Output "Stopped demo $($entry.name) (PID $($entry.id))."
}
Remove-Item -LiteralPath $stateFile
