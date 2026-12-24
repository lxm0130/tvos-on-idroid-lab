@echo off
cd /d "%~dp0"
chcp 65001 >nul
set PYTHONIOENCODING=utf-8
if not defined TV_ADDR set /p "TV_ADDR=Wireless ADB host:port: "
if not defined TV_ADB set "TV_ADB=adb"
"%TV_ADB%" connect "%TV_ADDR%"
if not defined TV_SERIAL set /p "TV_SERIAL=Expected Android serial: "
echo TV Drop: waiting up to 10 minutes for one confirmed package.
py -3 bridge.py
pause
