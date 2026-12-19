@echo off
cls
cd /d "%~dp0"

if exist ".\gradle-9.8.1\bin\gradle.bat" (
    set "GRADLE_HOME=%~dp0\gradle-9.8.1"
    set "PATH=%GRADLE_HOME%\bin;%PATH%"
)

if exist ".\jdk-25\bin\java.exe" (
    set "JAVA_HOME=%~dp0\jdk-25"
    set "PATH=%JAVA_HOME%\bin;%PATH%"
)

cmd /c gradlew clean build --no-daemon

if not defined NO_PAUSE pause
