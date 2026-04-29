@echo off
setlocal

set "ERRO=%~dp0"
set "JARRA=%ERRO%banaketa\eguraldia-krona.jar"

if not exist "%JARRA%" (
  call "%ERRO%eraiki.bat"
  if errorlevel 1 exit /b 1
)

java -jar "%JARRA%"
exit /b %errorlevel%
