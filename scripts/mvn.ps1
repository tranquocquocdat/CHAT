param([Parameter(ValueFromRemainingArguments=$true)][string[]]$MavenArguments)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$javaExecutable = (Get-Command java.exe -ErrorAction Stop).Source
$env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $javaExecutable)
& mvn.cmd '-f' "$projectRoot/sacompay-chat-service/pom.xml" "-Dmaven.repo.local=$projectRoot/.cache/m2" @MavenArguments
exit $LASTEXITCODE
