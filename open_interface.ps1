param([switch]$NoBrowser)
$ErrorActionPreference = 'Stop'
$taskUrl = 'http://127.0.0.1:8765'
$taskReady = $false
try {
    $health = Invoke-RestMethod -Uri ($taskUrl + '/api/health') -TimeoutSec 2
    $taskReady = $health.app -eq 'cloudsim-grupi11'
} catch { }
if (-not $taskReady) {
    $runtimeDir = Join-Path $PSScriptRoot 'build\interface-runtime'
    New-Item -ItemType Directory -Force -Path $runtimeDir | Out-Null
    $taskArguments = '-NoProfile -ExecutionPolicy Bypass -File "' + (Join-Path $PSScriptRoot 'run.ps1') + '" interface'
    $taskProcess = Start-Process -FilePath 'powershell.exe' -ArgumentList $taskArguments -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runtimeDir 'output.log') -RedirectStandardError (Join-Path $runtimeDir 'error.log')
    Set-Content -LiteralPath (Join-Path $runtimeDir 'launcher.pid') -Value $taskProcess.Id
    for ($attempt=0; $attempt -lt 40; $attempt++) {
        Start-Sleep -Milliseconds 500
        try {
            $health = Invoke-RestMethod -Uri ($taskUrl + '/api/health') -TimeoutSec 1
            if ($health.app -eq 'cloudsim-grupi11') { $taskReady=$true; break }
        } catch { }
        if ($taskProcess.HasExited) { break }
    }
}
if (-not $taskReady) { throw 'Nderfaqja nuk u hap. Shihni build\interface-runtime\error.log ose perdorni run.bat interface.' }
Write-Output ('Nderfaqja CloudSim: ' + $taskUrl)
if (-not $NoBrowser) { Start-Process -FilePath $taskUrl }
