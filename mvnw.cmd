@echo off
setlocal

set "MAVEN_VERSION=3.9.11"
set "BASE_DIR=%~dp0"
set "DIST_DIR=%BASE_DIR%.mvn\wrapper\dists"
set "MAVEN_HOME=%DIST_DIR%\apache-maven-%MAVEN_VERSION%"
set "MAVEN_CMD=%MAVEN_HOME%\bin\mvn.cmd"
set "MAVEN_ZIP=%DIST_DIR%\apache-maven-%MAVEN_VERSION%-bin.zip"

if exist "%MAVEN_CMD%" goto run_maven

if not exist "%DIST_DIR%" mkdir "%DIST_DIR%"

for /f "tokens=2 delims==" %%A in ('findstr /b "distributionUrl=" "%BASE_DIR%.mvn\wrapper\maven-wrapper.properties"') do set "MAVEN_URL=%%A"
if "%MAVEN_URL%"=="" (
  echo distributionUrl is missing from .mvn\wrapper\maven-wrapper.properties
  exit /b 1
)

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference='Stop';" ^
  "Invoke-WebRequest -Uri '%MAVEN_URL%' -OutFile '%MAVEN_ZIP%';" ^
  "Expand-Archive -Path '%MAVEN_ZIP%' -DestinationPath '%DIST_DIR%' -Force"
if errorlevel 1 exit /b 1

:run_maven
"%MAVEN_CMD%" %*
exit /b %ERRORLEVEL%
