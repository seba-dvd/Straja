@echo off
rem Double-click to stop Straja. Devices, history and settings are kept.
cd /d "%~dp0"
docker compose -f infra\docker-compose.yml -f infra\docker-compose.demo.yml --env-file .env stop
if errorlevel 1 pause
