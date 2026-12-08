#!/usr/bin/env pwsh
<#
.SYNOPSIS
    Quick start script để chạy SAMI ChatPay local trên Windows

.DESCRIPTION
    - Kiểm tra Java, Maven, Node
    - Build backend
    - Install frontend
    - Start services
    - Open browser

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File QUICK_START.ps1
#>

$ErrorActionPreference = "Stop"

Write-Host "🚀 SAMI ChatPay - Quick Start" -ForegroundColor Green
Write-Host "================================`n" -ForegroundColor Green

# Step 1: Kiểm tra requirements
Write-Host "📋 Step 1: Checking requirements..." -ForegroundColor Cyan

try {
    $java = java -version 2>&1
    Write-Host "✓ Java found" -ForegroundColor Green
} catch {
    Write-Host "✗ Java NOT found. Please install Java 21." -ForegroundColor Red
    Write-Host "  Download: https://www.microsoft.com/openjdk" -ForegroundColor Yellow
    exit 1
}

try {
    $mvn = mvn -version 2>&1 | Select-Object -First 1
    Write-Host "✓ Maven found" -ForegroundColor Green
} catch {
    Write-Host "✗ Maven NOT found. Please install Maven 3.9+." -ForegroundColor Red
    Write-Host "  Download: https://maven.apache.org/download.cgi" -ForegroundColor Yellow
    exit 1
}

try {
    $node = node -version
    Write-Host "✓ Node found: $node" -ForegroundColor Green
} catch {
    Write-Host "✗ Node NOT found. Please install Node 22+." -ForegroundColor Red
    Write-Host "  Download: https://nodejs.org/" -ForegroundColor Yellow
    exit 1
}

# Step 2: Setup JAVA_HOME
Write-Host "`n📌 Step 2: Setting up JAVA_HOME..." -ForegroundColor Cyan

# Try to find Java 21
$javaHomes = @(
    "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot",
    "C:\Program Files\Java\jdk-21*",
    "C:\Program Files\OpenJDK\jdk-21*"
)

$javaHome = $null
foreach ($path in $javaHomes) {
    if (Test-Path $path) {
        $javaHome = $path
        break
    }
}

if ($null -eq $javaHome) {
    Write-Host "⚠️  Could not auto-detect JAVA_HOME" -ForegroundColor Yellow
    Write-Host "   Setting to: C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot" -ForegroundColor Yellow
    $javaHome = "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot"
}

$env:JAVA_HOME = $javaHome
Write-Host "✓ JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Green

# Step 3: Check ports
Write-Host "`n🔌 Step 3: Checking ports..." -ForegroundColor Cyan

$ports = @{
    8080 = "Backend (Chat Service)"
    5173 = "Frontend (React)"
}

foreach ($port in $ports.Keys) {
    $portClient = New-Object System.Net.Sockets.TcpClient
    try {
        if ($portClient.ConnectAsync('127.0.0.1', $port).Wait(200) -and $portClient.Connected) {
            Write-Host "✗ Port $port is in use ($($ports[$port]))" -ForegroundColor Red
            Write-Host "  Run: powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1" -ForegroundColor Yellow
            exit 1
        }
        Write-Host "✓ Port $port available" -ForegroundColor Green
    } catch {
        Write-Host "✓ Port $port available" -ForegroundColor Green
    } finally {
        $portClient.Dispose()
    }
}

# Step 4: Run main script
Write-Host "`n🏗️  Step 4: Building and starting services..." -ForegroundColor Cyan
Write-Host "   This may take 2-5 minutes on first run`n" -ForegroundColor Yellow

$projectRoot = Split-Path -Parent $PSScriptRoot
$scriptPath = Join-Path $projectRoot "scripts\start-local.ps1"

if (Test-Path $scriptPath) {
    & powershell -ExecutionPolicy Bypass -File $scriptPath
} else {
    Write-Host "✗ start-local.ps1 not found at $scriptPath" -ForegroundColor Red
    exit 1
}

Write-Host "`n✅ SAMI ChatPay is running!" -ForegroundColor Green
Write-Host "================================" -ForegroundColor Green
Write-Host ""
Write-Host "🌐 Open your browser:" -ForegroundColor Cyan
Write-Host "   http://127.0.0.1:5173" -ForegroundColor Yellow
Write-Host ""
Write-Host "📚 Backend API:" -ForegroundColor Cyan
Write-Host "   http://127.0.0.1:8080" -ForegroundColor Yellow
Write-Host ""
Write-Host "📊 H2 Console:" -ForegroundColor Cyan
Write-Host "   http://127.0.0.1:8080/h2-console" -ForegroundColor Yellow
Write-Host ""
Write-Host "📖 Documentation:" -ForegroundColor Cyan
Write-Host "   ./docs/ folder or ./SETUP_LOCAL_GUIDE.md" -ForegroundColor Yellow
Write-Host ""
Write-Host "🛑 To stop services:" -ForegroundColor Cyan
Write-Host "   powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1" -ForegroundColor Yellow
Write-Host ""
Write-Host "💡 Tips:" -ForegroundColor Cyan
Write-Host "   - Frontend logs: .local/web.log" -ForegroundColor Yellow
Write-Host "   - Backend logs: .local/chat.log" -ForegroundColor Yellow
Write-Host "   - Database: .local/chat.h2.db (H2 file)" -ForegroundColor Yellow
Write-Host ""
