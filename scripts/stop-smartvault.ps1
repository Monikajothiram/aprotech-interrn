# ==============================================================================
# SmartVault Safe Stop Script
# Stops ONLY the SmartVault Java process; never touches MySQL or other apps.
# Invoked by stop-smartvault.bat
# ==============================================================================
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$ScriptDir   = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjectRoot = Split-Path -Parent $ScriptDir
$LogsDir     = Join-Path $ProjectRoot 'logs'
$PidFile     = Join-Path $LogsDir 'smartvault.pid'
$EnvFile     = Join-Path $ProjectRoot '.env'

function Write-Step($msg) { Write-Host "[SmartVault] $msg" -ForegroundColor Cyan }
function Write-Ok($msg)   { Write-Host "[SmartVault] $msg" -ForegroundColor Green }
function Write-Warn($msg) { Write-Host "[SmartVault] $msg" -ForegroundColor Yellow }

function Is-SmartVaultProcess([int]$ProcessId) {
    try {
        $proc = Get-CimInstance Win32_Process -Filter "ProcessId = $ProcessId" -ErrorAction SilentlyContinue
        if (-not $proc) { return $false }
        $name = [string]$proc.Name
        $cmd  = [string]$proc.CommandLine
        if ($name -notmatch '^java(w)?\.exe$') { return $false }
        return ($cmd -match 'smartvault-1\.0\.0\.jar' -or $cmd -match 'com\.smartvault\.SmartVaultApplication')
    } catch {
        return $false
    }
}

function Get-ConfiguredPort {
    if (Test-Path -LiteralPath $EnvFile) {
        foreach ($line in Get-Content -LiteralPath $EnvFile -ErrorAction SilentlyContinue) {
            if ($line -match '^\s*SERVER_PORT\s*=\s*(\d+)\s*$') {
                return [int]$Matches[1]
            }
        }
    }
    return 8080
}

Write-Host ''
Write-Host '============================================================' -ForegroundColor DarkCyan
Write-Host '   Stopping SmartVault' -ForegroundColor White
Write-Host '============================================================' -ForegroundColor DarkCyan
Write-Host ''

$stoppedCount = 0
$targetPids = New-Object System.Collections.Generic.HashSet[int]

# 1. Check recorded PID file
if (Test-Path -LiteralPath $PidFile) {
    $rawPid = (Get-Content -LiteralPath $PidFile -Raw -ErrorAction SilentlyContinue).Trim()
    if ($rawPid -match '^\d+$') {
        $recordedPid = [int]$rawPid
        if (Is-SmartVaultProcess $recordedPid) {
            [void]$targetPids.Add($recordedPid)
        } else {
            Write-Warn "Recorded PID $recordedPid is no longer a SmartVault process (stale PID file)."
        }
    }
}

# 2. Also find any running SmartVault Java instances (e.g., if PID file was missing/stale)
try {
    $matches = Get-CimInstance Win32_Process -Filter "Name = 'java.exe' OR Name = 'javaw.exe'" -ErrorAction SilentlyContinue |
        Where-Object {
            $_.CommandLine -match 'smartvault-1\.0\.0\.jar' -or
            $_.CommandLine -match 'com\.smartvault\.SmartVaultApplication'
        }
    foreach ($m in $matches) {
        [void]$targetPids.Add([int]$m.ProcessId)
    }
} catch { }

if ($targetPids.Count -eq 0) {
    Write-Ok 'SmartVault is not currently running.'
} else {
    foreach ($procId in $targetPids) {
        Write-Step "Stopping SmartVault process (PID $procId)..."
        try {
            Stop-Process -Id $procId -ErrorAction SilentlyContinue
            $waited = 0
            while ($waited -lt 10) {
                if (-not (Get-Process -Id $procId -ErrorAction SilentlyContinue)) { break }
                Start-Sleep -Seconds 1
                $waited++
            }
            if (Get-Process -Id $procId -ErrorAction SilentlyContinue) {
                Write-Warn "PID $procId did not exit gracefully; forcing stop..."
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
            }
            $stoppedCount++
            Write-Ok "Stopped SmartVault (PID $procId)."
        } catch {
            Write-Warn "Could not stop PID $procId`: $($_.Exception.Message)"
        }
    }
}

if (Test-Path -LiteralPath $PidFile) {
    Remove-Item -LiteralPath $PidFile -Force -ErrorAction SilentlyContinue
}

$port = Get-ConfiguredPort
Start-Sleep -Milliseconds 500
$stillListening = $false
try {
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if ($conn) { $stillListening = $true }
} catch { }

if ($stillListening) {
    Write-Warn "Note: Port $port is still in use by another process."
} else {
    Write-Ok "Port $port is free. MySQL and other services were not touched."
}
Write-Host ''
exit 0
