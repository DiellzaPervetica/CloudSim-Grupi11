@echo off
setlocal
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0run.ps1" %*
if errorlevel 1 (
  echo.
  echo Gabim. Lexoni mesazhin me siper dhe README.md.
  pause
  exit /b 1
)
echo.
echo Rezultatet jane ne dosjen results.
if "%~1"=="" pause
