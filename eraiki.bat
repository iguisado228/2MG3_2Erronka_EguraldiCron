@echo off
setlocal EnableExtensions DisableDelayedExpansion

set "ERRO=%~dp0"
set "ITURBURUA=%ERRO%iturburua"
set "KONPILATUA=%ERRO%konpilatua"
set "BANAKETA=%ERRO%banaketa"
set "MANIFESTUA=%KONPILATUA%\MANIFEST.MF"
set "ITURRI_ZERRENDA=%ERRO%iturriak.txt"
set "JAVAC_AGINDUA=javac"
set "JAR_AGINDUA=jar"

if defined JAVA_HOME (
  if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_AGINDUA=%JAVA_HOME%\bin\javac.exe"
  if exist "%JAVA_HOME%\bin\jar.exe" set "JAR_AGINDUA=%JAVA_HOME%\bin\jar.exe"
)

if "%JAVAC_AGINDUA%"=="javac" (
  for /f "delims=" %%I in ('where javac 2^>nul') do (
    if not defined JAVAC_AURKITUA (
      set "JAVAC_AURKITUA=%%~fI"
      set "JAVAC_AGINDUA=%%~fI"
      if exist "%%~dpIjar.exe" set "JAR_AGINDUA=%%~dpIjar.exe"
    )
  )
)

if not exist "%JAVAC_AGINDUA%" (
  where javac >nul 2>&1
  if errorlevel 1 (
    echo Ezin izan da javac aurkitu. Instalatu JDK bat edo konfiguratu JAVA_HOME.
    exit /b 1
  )
)

if not exist "%JAR_AGINDUA%" (
  where jar >nul 2>&1
  if errorlevel 1 (
    echo Ezin izan da jar aurkitu. Instalatu JDK bat edo konfiguratu JAVA_HOME.
    exit /b 1
  )
)

if exist "%KONPILATUA%" rmdir /s /q "%KONPILATUA%"
if exist "%BANAKETA%" rmdir /s /q "%BANAKETA%"

mkdir "%KONPILATUA%"
mkdir "%BANAKETA%"

dir /s /b "%ITURBURUA%\*.java" > "%ITURRI_ZERRENDA%"

"%JAVAC_AGINDUA%" -encoding UTF-8 -d "%KONPILATUA%" @"%ITURRI_ZERRENDA%"
if errorlevel 1 (
  del "%ITURRI_ZERRENDA%" >nul 2>&1
  exit /b 1
)

(
  echo Main-Class: eus.eguraldia.krona.EguraldiaKrona
) > "%MANIFESTUA%"

"%JAR_AGINDUA%" cfm "%BANAKETA%\eguraldia-krona.jar" "%MANIFESTUA%" -C "%KONPILATUA%" .
if errorlevel 1 (
  del "%ITURRI_ZERRENDA%" >nul 2>&1
  exit /b 1
)

del "%ITURRI_ZERRENDA%" >nul 2>&1

echo JAR fitxategia prest dago: "%BANAKETA%\eguraldia-krona.jar"
exit /b 0
