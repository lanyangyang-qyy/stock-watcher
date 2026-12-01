@echo off
chcp 65001 >nul
title stock-watcher backend (8806)
cd /d D:\MyProject\stock-watcher
set JAVA_HOME=C:\app\jdk17
set PATH=%JAVA_HOME%\bin;%PATH%
echo [1/1] Starting Spring Boot backend on port 8806 ...
call mvn spring-boot:run -DskipTests
pause
