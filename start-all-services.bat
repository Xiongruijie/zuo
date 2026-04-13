@echo off
setlocal EnableExtensions EnableDelayedExpansion

set "ROOT_DIR=%~dp0"
for %%I in ("%ROOT_DIR%.") do set "ROOT_DIR=%%~fI"

set "PY_PLATFORM_DIR=%ROOT_DIR%\zuofenglianghua\platform"
set "PY_VENV_DIR=%PY_PLATFORM_DIR%\.venv"
set "SPRING_PORT=8080"
set "PY_PLATFORM_PORT=5000"
set "INSTALL_ONLY=false"
set "START_SPRING=true"

if /I "%~1"=="--install-only" set "INSTALL_ONLY=true"

if not exist "%ROOT_DIR%\gradlew.bat" (
  echo [ERROR] gradlew.bat not found: %ROOT_DIR%\gradlew.bat
  exit /b 1
)

if not exist "%PY_PLATFORM_DIR%\run.py" (
  echo [ERROR] Python platform entry not found: %PY_PLATFORM_DIR%\run.py
  exit /b 1
)

call :ensure_python
if errorlevel 1 exit /b 1

if /I "%INSTALL_ONLY%"=="true" (
  exit /b 0
)

call :ensure_java
if errorlevel 1 (
  echo [WARN] Java not found in this shell. Skip Spring Boot startup.
  set "START_SPRING=false"
)

echo [INFO] Starting leader platform (Flask)...
start "Leader Platform - Flask" /D "%ROOT_DIR%" cmd /k "call ""%ROOT_DIR%\start-leader-platform.bat"""

if /I "%START_SPRING%"=="true" (
  echo [INFO] Starting style quant system Spring Boot...
  start "Style Quant System - Spring Boot" /D "%ROOT_DIR%" cmd /k "call ""%ROOT_DIR%\start-style-quant.bat"""
)

echo [OK] Startup commands sent.
if /I "%START_SPRING%"=="true" (
  echo [INFO] Style quant system: http://127.0.0.1:%SPRING_PORT%/
)
echo [INFO] Leader platform: http://127.0.0.1:%PY_PLATFORM_PORT%/
exit /b 0

:ensure_python
py -3 --version >nul 2>nul
if errorlevel 1 (
  echo [ERROR] py -3 not found. Install Python 3.10+ and add it to PATH.
  exit /b 1
)

if not exist "%PY_VENV_DIR%\Scripts\python.exe" (
  echo [INFO] Creating Python virtual environment...
  py -3 -m venv "%PY_VENV_DIR%"
  if errorlevel 1 (
    echo [ERROR] Failed to create Python virtual environment.
    exit /b 1
  )
)

echo [INFO] Installing/verifying Python dependencies...
"%PY_VENV_DIR%\Scripts\python.exe" -m pip install --disable-pip-version-check -r "%PY_PLATFORM_DIR%\requirements.txt"
if errorlevel 1 (
  echo [ERROR] Failed to install Python dependencies.
  exit /b 1
)

echo [OK] Python platform dependencies are ready.
exit /b 0

:ensure_java
where java >nul 2>nul
if %errorlevel%==0 (
  for /f "delims=" %%J in ('where java') do (
    echo [OK] Java: %%J
    goto :java_ready
  )
)

if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" (
  set "PATH=%JAVA_HOME%\bin;%PATH%"
  echo [OK] Java: %JAVA_HOME%\bin\java.exe
  goto :java_ready
)

echo [ERROR] Java not found. Install JDK 17 and set PATH or JAVA_HOME.
exit /b 1

:java_ready
exit /b 0
