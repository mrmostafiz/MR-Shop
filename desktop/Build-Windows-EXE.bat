@echo off
title MR Shop - Windows EXE Builder
setlocal
cd /d "%~dp0"

echo ============================================
echo   MR Shop Desktop (.exe) Builder
echo ============================================
echo.

where node >nul 2>&1
if errorlevel 1 (
  echo [ERROR] Node.js pawa jayni!
  echo Prothome https://nodejs.org theke LTS version install korun.
  pause
  exit /b 1
)

echo [1/3] Desktop dependencies install hocche...
call npm install
if errorlevel 1 (
  echo [ERROR] npm install fail hoyeche! Internet connection check korun.
  pause
  exit /b 1
)

echo.
echo [2/3] Offline web bundle o Windows .exe toiri hocche...
call npm run dist:win
if errorlevel 1 (
  echo [ERROR] EXE build fail hoyeche!
  pause
  exit /b 1
)

echo.
echo ============================================
echo   DONE! Apnar .exe file toiri hoye geche!
echo   Folder: %~dp0release
echo ============================================
explorer "%~dp0release"
pause
