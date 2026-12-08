$ErrorActionPreference = 'Stop'
$reportedHandoffCode = Read-Host 'Paste only the verification code returned by get_handoff in ChatGPT (do not read it from the local file)'
$reportedHandoffCode | & node (Join-Path $PSScriptRoot 'verify-readback.mjs')
exit $LASTEXITCODE
