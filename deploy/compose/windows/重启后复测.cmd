@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0"
"%USERPROFILE%\anaconda3\python.exe" -B -X utf8 -u local.py --test
if errorlevel 1 (echo 未通过，请看上方提示。) else (echo 已完成。)
pause
