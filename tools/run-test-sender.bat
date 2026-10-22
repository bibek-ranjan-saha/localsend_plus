@echo off
setlocal
cd /d "%~dp0"

where py >nul 2>&1
if %errorlevel%==0 (
    py -3 localsend_test_sender.py
) else (
    python localsend_test_sender.py
)

if errorlevel 1 pause
endlocal
