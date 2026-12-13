param(
    [ValidateSet('demo','legacy-demo','suite','sensitivity','original','sanity','single','reserved-single','enhanced','network-check','test','interface')]
    [string]$Mode = 'demo',
    [Parameter(ValueFromRemainingArguments=$true)] [string[]]$ExtraArgs
)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$jdkBin = $null
if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    $jdkBin = Join-Path $env:JAVA_HOME 'bin'
}
if (-not $jdkBin) {
    $compiler = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($compiler) { $jdkBin = Split-Path -Parent $compiler.Source }
}
if (-not $jdkBin) {
    $locations = @((Join-Path $PSScriptRoot 'runtime'), (Join-Path (Split-Path $PSScriptRoot -Parent) '.tools'))
    foreach ($location in $locations) {
        if (Test-Path -LiteralPath $location) {
            $found = Get-ChildItem -LiteralPath $location -Directory -Filter 'jdk*' |
                Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } |
                Select-Object -First 1
            if ($found) { $jdkBin = Join-Path $found.FullName 'bin'; break }
        }
    }
}
if (-not $jdkBin) { throw 'Kerkohet JDK 8 ose me i ri. Caktoni JAVA_HOME. Shihni README.md.' }
$buildDir = Join-Path $PSScriptRoot 'build\classes'
New-Item -ItemType Directory -Force -Path $buildDir | Out-Null
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Filter '*.java' -Recurse).FullName
& (Join-Path $jdkBin 'javac.exe') -encoding UTF-8 -cp 'lib\*' -d $buildDir @sources
if ($LASTEXITCODE -ne 0) { throw 'Kompilimi deshtoi.' }
$mainClass = if ($Mode -eq 'test') { 'al.grupi11.cloudsim.SelfTest' } elseif ($Mode -eq 'interface') { 'al.grupi11.cloudsim.DashboardServer' } else { 'al.grupi11.cloudsim.ExperimentRunner' }
$runArgs = if ($Mode -in @('test','interface')) { @() } else { @($Mode) + $ExtraArgs }
& (Join-Path $jdkBin 'java.exe') -Xmx2g -cp 'build\classes;lib\*' $mainClass @runArgs
if ($LASTEXITCODE -ne 0) { throw 'Ekzekutimi deshtoi.' }
