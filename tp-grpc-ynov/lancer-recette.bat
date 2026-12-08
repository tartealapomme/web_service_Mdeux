@echo off
cd /d "%~dp0"
powershell -ExecutionPolicy Bypass -File "%~dp0verifier-et-recette.ps1"
echo.
echo Termine. Journal : recette-log.txt
pause
