@echo off
setlocal EnableExtensions

set "ROOT_DIR=%~dp0"
for %%I in ("%ROOT_DIR%.") do set "ROOT_DIR=%%~fI"

set "PY_PLATFORM_DIR=%ROOT_DIR%\zuofenglianghua\platform"
set "PY_VENV_DIR=%PY_PLATFORM_DIR%\.venv"
set "SPRING_PORT=8080"

if not exist "%PY_PLATFORM_DIR%\run.py" (
  echo [ERROR] Python platform entry not found: %PY_PLATFORM_DIR%\run.py
  exit /b 1
)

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

cd /d "%PY_PLATFORM_DIR%"
if errorlevel 1 (
  echo [ERROR] Cannot switch to platform directory: %PY_PLATFORM_DIR%
  exit /b 1
)

set "STYLE_QUANT_SYSTEM_URL=http://127.0.0.1:%SPRING_PORT%/"
"%PY_VENV_DIR%\Scripts\python.exe" run.py
exit /b %errorlevel%
