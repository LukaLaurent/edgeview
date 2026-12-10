@echo off
title Edgeview
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0app\android\build-apk.ps1"
pause
