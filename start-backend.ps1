$ErrorActionPreference = "Stop"

$backendDirectory = Join-Path $PSScriptRoot "evagent"
$mavenWrapper = Join-Path $backendDirectory "mvnw.cmd"
if (-not (Test-Path -LiteralPath $mavenWrapper -PathType Leaf)) {
    throw "Spring Boot Maven wrapper was not found: $mavenWrapper"
}

$logDirectory = Join-Path $env:LOCALAPPDATA "EVSaathi\logs"
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null

$listener = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue |
    Select-Object -First 1
if ($listener) {
    $response = Invoke-WebRequest -Uri "http://localhost:8081/" -UseBasicParsing -TimeoutSec 10
    if ($response.StatusCode -ne 200 -or $response.Content -notmatch "EV Saathi") {
        throw "Port 8081 is occupied, but it is not serving the EV Saathi website."
    }

    Write-Output "EV Saathi backend is already running at http://localhost:8081/"
    exit 0
}

$existingRunner = Get-CimInstance Win32_Process |
    Where-Object {
        $_.CommandLine -and
        $_.CommandLine.IndexOf($backendDirectory, [StringComparison]::OrdinalIgnoreCase) -ge 0 -and
        $_.CommandLine -match "spring-boot:run"
    } |
    Select-Object -First 1

$runnerProcess = $null
if (-not $existingRunner) {
    $timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
    $stdoutLog = Join-Path $logDirectory "backend-$timestamp.log"
    $stderrLog = Join-Path $logDirectory "backend-$timestamp-error.log"
    $commandLine = '/d /s /c ""{0}" spring-boot:run"' -f $mavenWrapper
    $runnerProcess = Start-Process -FilePath $env:ComSpec `
        -ArgumentList $commandLine `
        -WorkingDirectory $backendDirectory `
        -WindowStyle Hidden `
        -RedirectStandardOutput $stdoutLog `
        -RedirectStandardError $stderrLog `
        -PassThru
} else {
    $stdoutLog = Join-Path $logDirectory "backend.log"
}

$deadline = [DateTime]::UtcNow.AddSeconds(180)
$lastError = $null
while ([DateTime]::UtcNow -lt $deadline) {
    try {
        $response = Invoke-WebRequest -Uri "http://localhost:8081/" -UseBasicParsing -TimeoutSec 5
    } catch {
        $lastError = $_.Exception.Message
        Start-Sleep -Seconds 2
        continue
    }

    if ($response.StatusCode -ne 200 -or $response.Content -notmatch "EV Saathi") {
        throw "Port 8081 responded, but it is not serving the EV Saathi website."
    }

    Write-Output "EV Saathi backend is ready at http://localhost:8081/"
    if ($runnerProcess) {
        Write-Output "Backend process ID: $($runnerProcess.Id)"
        Write-Output "Backend log: $stdoutLog"
    }
    exit 0
}

throw "EV Saathi did not become ready at http://localhost:8081/ within 180 seconds. Last connection error: $lastError. Check logs in $logDirectory."
