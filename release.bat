@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

REM ============================================================
REM  NX TPMS - build a release APK, publish it to the Release folder
REM  and push to GitHub. Installed apps then find it automatically.
REM
REM  Usage:   release.bat "what changed in this version"
REM           release.bat nobump "notes"     (rebuild the current version number)
REM ============================================================

set "BUMP=1"
if /i "%~1"=="nobump" (
    set "BUMP=0"
    shift
)
set "RELEASE_NOTES=%~1"

for /f "tokens=2 delims==" %%a in ('findstr /b "VERSION_CODE" version.properties') do set "CODE=%%a"
if "!BUMP!"=="1" (
    set /a CODE=CODE+1
    > version.properties echo VERSION_CODE=!CODE!
)
set "PAD=0!CODE!"
set "NAME=1.!PAD:~-2!"

echo.
echo Building release V!NAME! (code !CODE!) ...
call gradlew.bat :app:publishRelease --console=plain
if errorlevel 1 (
    echo.
    echo *** Build failed - nothing was committed. ***
    if "!BUMP!"=="1" (
        set /a CODE=CODE-1
        > version.properties echo VERSION_CODE=!CODE!
        echo Version number put back to !CODE!.
    )
    pause
    exit /b 1
)

echo.
echo Committing and pushing V!NAME! ...
call commit-push.bat Release V!NAME!
endlocal
