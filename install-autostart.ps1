$ErrorActionPreference = "Stop"

$startScript = Join-Path $PSScriptRoot "start-backend.ps1"
if (-not (Test-Path -LiteralPath $startScript -PathType Leaf)) {
    throw "Backend startup script was not found: $startScript"
}

$powerShell = Join-Path $env:SystemRoot "System32\WindowsPowerShell\v1.0\powershell.exe"
if (-not (Test-Path -LiteralPath $powerShell -PathType Leaf)) {
    throw "Windows PowerShell was not found: $powerShell"
}

$startupDirectory = [Environment]::GetFolderPath("Startup")
if (-not (Test-Path -LiteralPath $startupDirectory -PathType Container)) {
    throw "The current user's Startup folder was not found: $startupDirectory"
}

$shortcutPath = Join-Path $startupDirectory "EV Saathi Backend.lnk"
$shell = New-Object -ComObject WScript.Shell
$shortcut = $shell.CreateShortcut($shortcutPath)
$shortcut.TargetPath = $powerShell
$shortcut.Arguments = '-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File "' + $startScript + '"'
$shortcut.WorkingDirectory = $PSScriptRoot
$shortcut.WindowStyle = 7
$shortcut.Description = "Start the EV Saathi Spring Boot backend at Windows sign-in."
$shortcut.Save()

Write-Output "Automatic startup is enabled for this Windows account."
Write-Output "Startup shortcut: $shortcutPath"
& $startScript
