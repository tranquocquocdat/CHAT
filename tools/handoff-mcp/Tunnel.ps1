param(
    [ValidateSet('Install','Configure','Doctor','Start','Status')]
    [string]$Action = 'Start',
    [string]$TunnelId
)
$ErrorActionPreference = 'Stop'
$handoffRepo = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$handoffPrivate = Join-Path $handoffRepo '.local/handoff-mcp'
$handoffInstall = Join-Path $handoffPrivate 'install.json'
$handoffProfile = Join-Path $handoffPrivate 'profiles/sacombank-handoff.yaml'
$handoffKeyFile = Join-Path $handoffPrivate 'runtime-key.xml'
$handoffHealthFile = Join-Path $handoffPrivate 'health.url'
New-Item -ItemType Directory -Force $handoffPrivate | Out-Null

if ($Action -eq 'Install') {
    if ([System.Runtime.InteropServices.RuntimeInformation]::OSArchitecture.ToString() -ne 'X64') {
        throw 'This installer targets Windows x64. Select the matching official release asset for this host.'
    }
    $release = Invoke-RestMethod -Uri 'https://api.github.com/repos/openai/tunnel-client/releases/latest'
    $assetName = "tunnel-client-$($release.tag_name)-windows-amd64.zip"
    $asset = $release.assets | Where-Object { $_.name -eq $assetName }
    $sums = $release.assets | Where-Object { $_.name -eq 'SHA256SUMS.txt' }
    if (-not $asset -or -not $sums) { throw 'Official Windows archive/checksum asset is missing.' }
    $directory = Join-Path $handoffPrivate "tunnel-client-$($release.tag_name)"
    New-Item -ItemType Directory -Force $directory | Out-Null
    $archive = Join-Path $directory 'client.zip'
    $sumFile = Join-Path $directory 'SHA256SUMS.txt'
    Invoke-WebRequest -UseBasicParsing -Uri $sums.browser_download_url -OutFile $sumFile
    $line = Get-Content -LiteralPath $sumFile | Where-Object { ($_ -split '\s+')[-1] -eq $assetName }
    if (-not $line) { throw 'Official checksum was not found.' }
    Invoke-WebRequest -UseBasicParsing -Uri $asset.browser_download_url -OutFile $archive
    $actual = (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash
    if ($actual -ne ($line -split '\s+')[0]) { throw 'Checksum mismatch. Archive will not be executed.' }
    $binaryDir = Join-Path $directory 'bin'
    Expand-Archive -LiteralPath $archive -DestinationPath $binaryDir -Force
    $executable = Get-ChildItem -LiteralPath $binaryDir -Recurse -Filter tunnel-client.exe | Select-Object -First 1 -ExpandProperty FullName
    if (-not $executable) { throw 'Verified archive did not contain tunnel-client.exe.' }
    @{ version=$release.tag_name; executable=$executable; archiveSha256=$actual; source=$asset.browser_download_url } | ConvertTo-Json | Set-Content -LiteralPath $handoffInstall -Encoding UTF8
    & $executable --version
    exit $LASTEXITCODE
}

if (-not (Test-Path -LiteralPath $handoffInstall)) { throw 'Run Tunnel.ps1 -Action Install first.' }
$handoffExe = (Get-Content -LiteralPath $handoffInstall -Raw | ConvertFrom-Json).executable
if (-not (Test-Path -LiteralPath $handoffExe)) { throw 'Tunnel executable is missing; run Install again.' }

if ($Action -eq 'Configure') {
    if (-not $TunnelId) { $TunnelId = Read-Host 'Tunnel ID created in your personal Platform organization' }
    if ($TunnelId -notmatch '^tunnel_[A-Za-z0-9_-]+$') { throw 'Enter the actual tunnel_id from Platform; do not paste an API key here.' }
    $nodePath = (Get-Command node.exe -ErrorAction Stop).Source
    $serverPath = Join-Path $PSScriptRoot 'server.mjs'
    $mcpCommand = '"' + $nodePath.Replace('\','/') + '" "' + $serverPath.Replace('\','/') + '"'
    # PowerShell 5/Legacy native argument passing strips nested quotes unless escaped.
    $nativePassing = Get-Variable PSNativeCommandArgumentPassing -ValueOnly -ErrorAction SilentlyContinue
    if ($PSVersionTable.PSVersion.Major -le 5 -or $nativePassing -eq 'Legacy') {
        $mcpCommand = $mcpCommand.Replace('"','\"')
    }
    $profileDir = Split-Path -Parent $handoffProfile
    New-Item -ItemType Directory -Force $profileDir | Out-Null
    if (Test-Path -LiteralPath $handoffProfile) {
        Copy-Item -LiteralPath $handoffProfile -Destination ($handoffProfile + '.backup.' + (Get-Date -Format 'yyyyMMddHHmmssfff'))
    }
    & $handoffExe init --sample sample_mcp_stdio_local --profile sacombank-handoff --profile-dir $profileDir --tunnel-id $TunnelId --mcp-command $mcpCommand --health-listen-addr '127.0.0.1:0' --force
    if ($LASTEXITCODE -ne 0) { throw 'Official profile initialization failed.' }
    if (-not (Test-Path -LiteralPath $handoffProfile)) { throw 'Expected profile path not found; inspect init output before continuing.' }
    $runtimeSecret = Read-Host 'Restricted runtime API key with Tunnels Read+Use (input hidden; never paste this in chat)' -AsSecureString
    if ($runtimeSecret.Length -eq 0) { throw 'Runtime key was empty.' }
    $runtimeSecret | Export-Clixml -LiteralPath $handoffKeyFile
    Write-Output 'Profile configured. Runtime key encrypted by Windows for the current user. Run Doctor, then Start.'
    exit 0
}

if ($Action -eq 'Status') {
    if (-not (Test-Path -LiteralPath $handoffHealthFile)) { throw 'No health URL is recorded. Start the tunnel first.' }
    $url = [uri](Get-Content -LiteralPath $handoffHealthFile -Raw).Trim()
    if ($url.Scheme -ne 'http' -or $url.Host -ne '127.0.0.1') { throw 'Refusing a non-loopback health URL.' }
    & $handoffExe health --url-file $handoffHealthFile --json
    exit $LASTEXITCODE
}

if (-not (Test-Path -LiteralPath $handoffProfile) -or -not (Test-Path -LiteralPath $handoffKeyFile)) {
    throw 'Waiting for Platform UI: create/associate your tunnel and runtime key, then run Configure. No tunnel is connected yet.'
}
$previousControlPlaneKey = $env:CONTROL_PLANE_API_KEY
try {
    $runtimeSecret = Import-Clixml -LiteralPath $handoffKeyFile
    $credential = New-Object System.Management.Automation.PSCredential('tunnel-runtime', $runtimeSecret)
    $env:CONTROL_PLANE_API_KEY = $credential.GetNetworkCredential().Password
    & $handoffExe doctor --profile-file $handoffProfile --explain
    if ($LASTEXITCODE -ne 0) { throw 'Tunnel doctor did not pass. Check the tunnel association, key and Tunnels Read+Use permission.' }
    if ($Action -eq 'Doctor') { exit 0 }
    Write-Output 'Starting the private tunnel and its stdio MCP child. Keep this terminal open; Ctrl+C stops it.'
    & $handoffExe run --profile-file $handoffProfile --health.listen-addr '127.0.0.1:0' --health.url-file $handoffHealthFile
    $handoffExitCode = $LASTEXITCODE
} finally {
    $env:CONTROL_PLANE_API_KEY = $previousControlPlaneKey
    $runtimeSecret = $null
    $credential = $null
}
exit $handoffExitCode
