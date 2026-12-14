@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

REM ============================================================
REM  NX TPMS - stage, commit and push helper
REM
REM  Usage:
REM     commit-push.bat "your commit message"
REM     commit-push.bat            (you'll be prompted for a message)
REM
REM  Place this file in the repository root (next to settings.gradle.kts).
REM ============================================================

REM Use all command-line arguments as the commit message.
set "MSG=%*"
REM Strip any double quotes so they cannot break git commit -m.
set "MSG=!MSG:"=!"

REM If none given, prompt; if still blank, use a timestamp.
if "!MSG!"=="" set /p "MSG=Enter commit message: "
if "!MSG!"=="" set "MSG=Update %DATE% %TIME%"

echo.
echo Repository : %CD%
for /f "delims=" %%B in ('git rev-parse --abbrev-ref HEAD 2^>nul') do set "BRANCH=%%B"
echo Branch     : !BRANCH!
echo Message    : !MSG!
echo.

echo === Staging all changes ===
git add -A
if errorlevel 1 goto :error

echo.
echo === Changes to be committed ===
git status --short

echo.
echo === Committing ===
git commit -m "!MSG!"
if errorlevel 1 (
    echo.
    echo Nothing to commit ^(or commit failed^). Trying push anyway...
)

echo.
echo === Pushing to origin/!BRANCH! ===
git push
if errorlevel 1 goto :error

echo.
echo Done.
goto :end

:error
echo.
echo *** A git command failed. See the messages above. ***

:end
echo.
pause
endlocal
