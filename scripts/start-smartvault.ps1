# ==============================================================================
# SmartVault One-Click Startup Script (No Hardcoded Secrets)
# Invoked by start-smartvault.bat
# ==============================================================================
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$ScriptDir   = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjectRoot = Split-Path -Parent $ScriptDir
$EnvFile     = Join-Path $ProjectRoot '.env'
$LogsDir     = Join-Path $ProjectRoot 'logs'
$PidFile     = Join-Path $LogsDir 'smartvault.pid'
$StdoutLog   = Join-Path $LogsDir 'smartvault-stdout.log'
$StderrLog   = Join-Path $LogsDir 'smartvault-stderr.log'
$AppLog      = Join-Path $LogsDir 'smartvault.log'
$JarPath     = Join-Path $ProjectRoot 'target\smartvault-1.0.0.jar'

function Write-Step($msg) { Write-Host "[SmartVault] $msg" -ForegroundColor Cyan }
function Write-Ok($msg)   { Write-Host "[SmartVault] $msg" -ForegroundColor Green }
function Write-Warn($msg) { Write-Host "[SmartVault] $msg" -ForegroundColor Yellow }
function Write-Err($msg)  { Write-Host "[SmartVault] ERROR: $msg" -ForegroundColor Red }

function Get-JavaMajorVersion([string]$JavaExe) {
    $prevEap = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = (& $JavaExe -version 2>&1 | ForEach-Object { "$_" }) -join "`n"
        if ($output -match 'version\s+"(\d+)(?:\.(\d+))?') {
            return [int]$Matches[1]
        }
    } catch { } finally {
        $ErrorActionPreference = $prevEap
    }
    return 0
}

function Find-JavaHome {
    $candidates = New-Object System.Collections.Generic.List[string]

    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        $candidates.Add($env:JAVA_HOME)
    }

    $searchRoots = @(
        'C:\Program Files\Microsoft',
        'C:\Program Files\Java',
        'C:\Program Files\Eclipse Adoptium',
        'C:\Program Files\Zulu',
        'C:\Program Files\Amazon Corretto',
        'C:\Program Files\BellSoft'
    )
    foreach ($root in $searchRoots) {
        if (Test-Path $root) {
            Get-ChildItem -Path $root -Directory -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -match 'jdk|zulu|corretto|temurin' } |
                Sort-Object Name -Descending |
                ForEach-Object {
                    if (Test-Path (Join-Path $_.FullName 'bin\java.exe')) {
                        $candidates.Add($_.FullName)
                    }
                }
        }
    }

    $cmd = Get-Command java.exe -ErrorAction SilentlyContinue
    if ($cmd -and $cmd.Source) {
        $javaBin = Split-Path -Parent $cmd.Source
        $javaRoot = Split-Path -Parent $javaBin
        if (Test-Path (Join-Path $javaRoot 'bin\java.exe')) {
            $candidates.Add($javaRoot)
        }
    }

    foreach ($candidate in ($candidates | Select-Object -Unique)) {
        $javaExe = Join-Path $candidate 'bin\java.exe'
        $major = Get-JavaMajorVersion $javaExe
        if ($major -ge 21) {
            return @{ Home = $candidate; Exe = $javaExe; Major = $major }
        }
    }
    return $null
}

function Load-DotEnv([string]$Path) {
    $loaded = @{}
    foreach ($rawLine in [System.IO.File]::ReadAllLines($Path, [System.Text.Encoding]::UTF8)) {
        $line = $rawLine.Trim()
        if ($line.Length -eq 0 -or $line.StartsWith('#')) { continue }
        if ($line.StartsWith('export ')) { $line = $line.Substring(7).Trim() }
        $eqIdx = $line.IndexOf('=')
        if ($eqIdx -le 0) { continue }
        $key = $line.Substring(0, $eqIdx).Trim()
        $val = $line.Substring($eqIdx + 1).Trim()
        if (($val.StartsWith('"') -and $val.EndsWith('"') -and $val.Length -ge 2) -or
            ($val.StartsWith("'") -and $val.EndsWith("'") -and $val.Length -ge 2)) {
            $val = $val.Substring(1, $val.Length - 2)
        }
        if ($key -match '^[A-Za-z_][A-Za-z0-9_]*$') {
            [System.Environment]::SetEnvironmentVariable($key, $val, 'Process')
            $loaded[$key] = $true
        }
    }
    return $loaded.Count
}

function Test-TcpPort([string]$HostName, [int]$Port, [int]$TimeoutMs = 2000) {
    $client = $null
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $ar = $client.BeginConnect($HostName, $Port, $null, $null)
        if (-not $ar.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) { return $false }
        $client.EndConnect($ar)
        return $true
    } catch {
        return $false
    } finally {
        if ($client) { $client.Dispose() }
    }
}

function Test-SmartVaultHealth([int]$Port) {
    try {
        $resp = Invoke-RestMethod -Uri "http://localhost:$Port/actuator/health" -TimeoutSec 3 -ErrorAction Stop
        return ($resp -and $resp.status -eq 'UP')
    } catch {
        return $false
    }
}

function Test-Placeholder([string]$Value) {
    if ([string]::IsNullOrWhiteSpace($Value)) { return $true }
    return ($Value -match '^(CHANGE_ME|REPLACE_WITH)')
}

try {
    Set-Location -LiteralPath $ProjectRoot
    New-Item -ItemType Directory -Path $LogsDir -Force | Out-Null

    Write-Host ''
    Write-Host '============================================================' -ForegroundColor DarkCyan
    Write-Host '   SmartVault - Secure Document Management Platform' -ForegroundColor White
    Write-Host '============================================================' -ForegroundColor DarkCyan
    Write-Host ''

    # 1. Detect Java & configure JAVA_HOME (process scope)
    Write-Step 'Checking Java runtime...'
    $javaInfo = Find-JavaHome
    if (-not $javaInfo) {
        Write-Err 'Java 21 or newer was not found on this machine.'
        Write-Host 'Install Microsoft OpenJDK 21/25 or set JAVA_HOME to your JDK directory.'
        exit 1
    }
    $env:JAVA_HOME = $javaInfo.Home
    $env:Path = "$($javaInfo.Home)\bin;$env:Path"
    Write-Ok "Using Java $($javaInfo.Major) ($($javaInfo.Home))"

    # 2. Load environment variables from local .env (never hardcoded)
    Write-Step 'Loading local configuration from .env...'
    if (-not (Test-Path -LiteralPath $EnvFile)) {
        Write-Err "Local configuration file '.env' not found at: $EnvFile"
        Write-Host ''
        Write-Host 'Please create .env from .env.example:' -ForegroundColor Yellow
        Write-Host '  1. Copy .env.example to .env'
        Write-Host '  2. Set DB_USERNAME, DB_PASSWORD, and SMARTVAULT_MASTER_KEY'
        Write-Host '     (Generate a key with: .\scripts\generate-master-key.ps1)'
        Write-Host '  3. Optionally set SMARTVAULT_ADMIN_EMAIL and SMARTVAULT_ADMIN_PASSWORD'
        exit 1
    }
    $varCount = Load-DotEnv $EnvFile
    Write-Ok "Loaded $varCount configuration variable(s) from .env"

    # Validate required settings without printing secrets
    $missing = @()
    foreach ($req in @('DB_USERNAME', 'DB_PASSWORD', 'SMARTVAULT_MASTER_KEY')) {
        $v = [System.Environment]::GetEnvironmentVariable($req, 'Process')
        if (Test-Placeholder $v) { $missing += $req }
    }
    if ($missing.Count -gt 0) {
        Write-Err "Missing or placeholder value(s) in .env: $($missing -join ', ')"
        Write-Host 'Please update .env with real values before starting SmartVault.' -ForegroundColor Yellow
        exit 1
    }

    # Validate master key format (Base64-encoded 32 bytes) without revealing it
    try {
        $keyBytes = [Convert]::FromBase64String(([System.Environment]::GetEnvironmentVariable('SMARTVAULT_MASTER_KEY', 'Process')).Trim())
        $keyLen = $keyBytes.Length
        [Array]::Clear($keyBytes, 0, $keyBytes.Length)
        if ($keyLen -ne 32) {
            Write-Err "SMARTVAULT_MASTER_KEY must decode to exactly 32 bytes (256 bits); got $keyLen bytes."
            exit 1
        }
    } catch {
        Write-Err 'SMARTVAULT_MASTER_KEY is not valid Base64.'
        exit 1
    }

    # Defaults for optional variables
    $ServerPort = if ($env:SERVER_PORT) { [int]$env:SERVER_PORT } else { 8080 }
    $DbHost     = if ($env:DB_HOST)     { $env:DB_HOST.Trim() } else { 'localhost' }
    $DbPort     = if ($env:DB_PORT)     { [int]$env:DB_PORT } else { 3306 }
    $DbName     = if ($env:DB_NAME)     { $env:DB_NAME.Trim() } else { 'smartvault' }
    if (-not $env:SPRING_PROFILES_ACTIVE) { $env:SPRING_PROFILES_ACTIVE = 'dev' }
    if (-not $env:SMARTVAULT_STORAGE_ROOT) { $env:SMARTVAULT_STORAGE_ROOT = './smartvault-storage' }

    # 3. Check if already running
    if (Test-SmartVaultHealth $ServerPort) {
        Write-Ok "SmartVault is already running at http://localhost:$ServerPort"
        Write-Step 'Opening SmartVault in your default browser...'
        Start-Process "http://localhost:$ServerPort"
        exit 0
    }
    if (Test-TcpPort '127.0.0.1' $ServerPort 500) {
        Write-Err "Port $ServerPort is already in use by another application (or SmartVault is still starting)."
        Write-Host "Stop the conflicting process or change SERVER_PORT in .env, or run stop-smartvault.bat." -ForegroundColor Yellow
        exit 1
    }

    # 4. Check MySQL service & TCP connectivity
    Write-Step "Checking MySQL connectivity ($DbHost`:$DbPort)..."
    if ($DbHost -in @('localhost', '127.0.0.1', '::1')) {
        $mysqlSvc = Get-Service -Name 'MySQL*' -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($mysqlSvc) {
            if ($mysqlSvc.Status -ne 'Running') {
                Write-Warn "MySQL service '$($mysqlSvc.Name)' is $($mysqlSvc.Status). Attempting to start..."
                try {
                    Start-Service -Name $mysqlSvc.Name -ErrorAction Stop
                    $mysqlSvc.WaitForStatus('Running', [TimeSpan]::FromSeconds(20))
                    Write-Ok "Started MySQL service '$($mysqlSvc.Name)'."
                } catch {
                    Write-Err "Could not start MySQL service '$($mysqlSvc.Name)'. Run this script as Administrator or start MySQL manually from services.msc."
                    exit 1
                }
            } else {
                Write-Ok "MySQL service '$($mysqlSvc.Name)' is running."
            }
        }
    }

    if (-not (Test-TcpPort $DbHost $DbPort 3000)) {
        Write-Err "Cannot reach MySQL at $DbHost`:$DbPort."
        Write-Host 'Ensure MySQL is running and DB_HOST / DB_PORT in .env are correct.' -ForegroundColor Yellow
        exit 1
    }
    Write-Ok "MySQL port $DbPort is reachable."

    # Check MySQL auth using MYSQL_PWD (never passes password on CLI)
    $mysqlCli = Get-Command mysql.exe -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source -First 1
    if (-not $mysqlCli) {
        $candidateCli = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
        if (Test-Path $candidateCli) { $mysqlCli = $candidateCli }
    }
    if ($mysqlCli) {
        $prevMysqlPwd = $env:MYSQL_PWD
        $prevEap = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $env:MYSQL_PWD = $env:DB_PASSWORD
            $dbCheckOut = (& $mysqlCli --protocol=TCP -h $DbHost -P $DbPort -u $env:DB_USERNAME --connect-timeout=5 -e "SELECT 1;" 2>&1 | ForEach-Object { "$_" }) -join "`n"
            $mysqlExit = $LASTEXITCODE
            if ($mysqlExit -ne 0) {
                Write-Err "MySQL authentication failed for user '$($env:DB_USERNAME)' at $DbHost`:$DbPort."
                Write-Host $dbCheckOut.Trim() -ForegroundColor DarkYellow
                Write-Host 'Verify DB_USERNAME and DB_PASSWORD in .env match an existing MySQL account.' -ForegroundColor Yellow
                exit 1
            }
            Write-Ok "MySQL authentication succeeded for '$($env:DB_USERNAME)' (database: '$DbName')."
        } finally {
            $ErrorActionPreference = $prevEap
            if ($null -eq $prevMysqlPwd) {
                Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
            } else {
                $env:MYSQL_PWD = $prevMysqlPwd
            }
        }
    }

    # 5. Ensure executable JAR exists
    if (-not (Test-Path -LiteralPath $JarPath)) {
        Write-Step 'Application JAR not found. Building with Maven Wrapper (this may take a minute)...'
        $mvnw = Join-Path $ProjectRoot 'mvnw.cmd'
        if (-not (Test-Path -LiteralPath $mvnw)) {
            Write-Err "Neither $JarPath nor mvnw.cmd was found."
            exit 1
        }
        & $mvnw package -DskipTests
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $JarPath)) {
            Write-Err 'Maven build failed. Review the output above.'
            exit 1
        }
        Write-Ok 'Build completed.'
    }

    # 6. Start SmartVault as an independent background process
    Write-Step "Starting SmartVault on http://localhost:$ServerPort (profile: $($env:SPRING_PROFILES_ACTIVE))..."
    if (Test-Path -LiteralPath $StdoutLog) { Remove-Item -LiteralPath $StdoutLog -Force -ErrorAction SilentlyContinue }
    if (Test-Path -LiteralPath $StderrLog) { Remove-Item -LiteralPath $StderrLog -Force -ErrorAction SilentlyContinue }

    $javaArgs = @(
        '-jar',
        "`"$JarPath`"",
        "--server.port=$ServerPort"
    )
    $proc = Start-Process -FilePath $javaInfo.Exe `
                          -ArgumentList $javaArgs `
                          -WorkingDirectory $ProjectRoot `
                          -WindowStyle Hidden `
                          -RedirectStandardOutput $StdoutLog `
                          -RedirectStandardError $StderrLog `
                          -PassThru

    Set-Content -LiteralPath $PidFile -Value $proc.Id -Encoding ASCII
    Write-Step "SmartVault launched (PID $($proc.Id)). Waiting for application to be ready..."

    # 7. Poll health endpoint until ready
    $maxWaitSeconds = 120
    $ready = $false
    for ($i = 1; $i -le $maxWaitSeconds; $i++) {
        $proc.Refresh()
        if ($proc.HasExited) {
            Write-Err "SmartVault stopped unexpectedly during startup (exit code $($proc.ExitCode))."
            if (Test-Path -LiteralPath $StderrLog) {
                $errTail = Get-Content -LiteralPath $StderrLog -Tail 25 -ErrorAction SilentlyContinue
                if ($errTail) { Write-Host ($errTail -join "`n") -ForegroundColor DarkYellow }
            }
            if (Test-Path -LiteralPath $AppLog) {
                Write-Host '--- Recent application log ---' -ForegroundColor Yellow
                Get-Content -LiteralPath $AppLog -Tail 25 -ErrorAction SilentlyContinue | ForEach-Object { Write-Host $_ }
            }
            Remove-Item -LiteralPath $PidFile -Force -ErrorAction SilentlyContinue
            exit 1
        }

        if (Test-SmartVaultHealth $ServerPort) {
            $ready = $true
            break
        }
        if ($i % 5 -eq 0) { Write-Host "  ...still starting (${i}s elapsed)" -ForegroundColor DarkGray }
        Start-Sleep -Seconds 1
    }

    if (-not $ready) {
        Write-Err "Timed out waiting for SmartVault on http://localhost:$ServerPort/actuator/health after ${maxWaitSeconds}s."
        Write-Host "Check logs at: $AppLog and $StderrLog" -ForegroundColor Yellow
        exit 1
    }

    # 8. Open browser
    Write-Host ''
    Write-Ok "SmartVault is READY at http://localhost:$ServerPort (PID $($proc.Id))"
    Write-Host "  Logs : $AppLog" -ForegroundColor Gray
    Write-Host "  Stop : Double-click stop-smartvault.bat" -ForegroundColor Gray
    Write-Host ''
    Write-Step "Opening http://localhost:$ServerPort in your default browser..."
    Start-Process "http://localhost:$ServerPort"
    exit 0
} catch {
    Write-Err $_.Exception.Message
    exit 1
}
