@echo off
rem Double-click to start Straja and open the dashboard. Run it again after changing .env.
setlocal
cd /d "%~dp0"
title Straja

docker info >nul 2>&1
if errorlevel 1 (
  echo Docker Desktop is not running. Open it, wait for "Engine running", then try again.
  goto :failed
)
if not exist ".env" (
  echo The .env file is missing. Copy .env.example to .env and replace every change-me value.
  goto :failed
)

echo Starting Straja. The first start takes a few minutes...
docker compose -f infra\docker-compose.yml -f infra\docker-compose.demo.yml --env-file .env up -d --build --wait
if errorlevel 1 (
  echo.
  echo Straja did not start. The lines above say why.
  goto :failed
)
echo.
echo Straja is running: http://localhost:5173
start "" http://localhost:5173
exit /b 0

:failed
echo.
pause
exit /b 1
