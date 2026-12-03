@echo off
setlocal
echo ======================================================
echo   Building Aura Music Windows Installer (.exe + .msi)
echo ======================================================
cd /d "%~dp0\..\.."

where javac >nul 2>&1
if errorlevel 1 (
    echo [ERROR] JDK 25+ not found in PATH. Please install Eclipse Temurin JDK 25+.
    exit /b 1
)

call gradlew.bat :desktop:packageExe :desktop:packageMsi :desktop:createDistributable --console=plain
if errorlevel 1 (
    echo [ERROR] Windows build failed! Make sure WiX Toolset 3.x is installed for .exe generation.
    exit /b 1
)

echo.
echo [SUCCESS] Windows builds generated under:
echo   desktop\build\compose\binaries\main\exe\
echo   desktop\build\compose\binaries\main\msi\
echo   desktop\build\compose\binaries\main\app\Aura Music\Aura Music.exe
endlocal
