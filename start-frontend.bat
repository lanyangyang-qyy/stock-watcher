@echo off
chcp 65001 >nul
title stock-watcher frontend (5173)
cd /d D:\MyProject\stock-watcher\frontend
echo [1/1] Starting Vue dev server on port 5173 ...
call npm run dev
pause
