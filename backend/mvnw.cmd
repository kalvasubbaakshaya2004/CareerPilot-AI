@echo off
setlocal enabledelayedexpansion

where mvn >nul 2>nul
if %ERRORLEVEL%==0 (
    mvn %*
    exit /b %ERRORLEVEL%
)

set "WRAPPER_ROOT=%USERPROFILE%\.m2\wrapper\dists"
set "MVN_EXEC="

if exist "%WRAPPER_ROOT%" (
    for /f "delims=" %%F in ('dir /b /s "%WRAPPER_ROOT%\mvn.cmd" 2^>nul') do (
        set "MVN_EXEC=%%F"
        goto :found_mvn
    )
)

echo Maven not found on PATH or in %WRAPPER_ROOT%. Downloading Apache Maven 3.9.6...
set "MAVEN_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.6/apache-maven-3.9.6-bin.zip"
set "DEST_DIR=%WRAPPER_ROOT%\apache-maven-3.9.6\manual"
set "ZIP_FILE=%DEST_DIR%\apache-maven-3.9.6-bin.zip"

if not exist "%DEST_DIR%" mkdir "%DEST_DIR%"
powershell -NoProfile -Command "Invoke-WebRequest -Uri '%MAVEN_URL%' -OutFile '%ZIP_FILE%'; Expand-Archive -Path '%ZIP_FILE%' -DestinationPath '%DEST_DIR%' -Force; Remove-Item '%ZIP_FILE%'"
set "MVN_EXEC=%DEST_DIR%\apache-maven-3.9.6\bin\mvn.cmd"

:found_mvn
if not exist "%MVN_EXEC%" (
    echo ERROR: Unable to locate or install Maven.
    exit /b 1
)
call "%MVN_EXEC%" %*
exit /b %ERRORLEVEL%

