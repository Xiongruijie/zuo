@echo off
setlocal EnableExtensions

set "ROOT_DIR=%~dp0"
for %%I in ("%ROOT_DIR%.") do set "ROOT_DIR=%%~fI"

cd /d "%ROOT_DIR%"
if errorlevel 1 (
  echo [ERROR] Cannot switch to root directory: %ROOT_DIR%
  exit /b 1
)

where java >nul 2>nul
if not %errorlevel%==0 (
  if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" (
    set "PATH=%JAVA_HOME%\bin;%PATH%"
  )
)

where java >nul 2>nul
if not %errorlevel%==0 (
  echo [ERROR] Java not found. Please configure PATH or JAVA_HOME.
  exit /b 1
)

if not defined APP_DEMO_MODE set "APP_DEMO_MODE=false"
call gradlew.bat bootRun
exit /b %errorlevel%
