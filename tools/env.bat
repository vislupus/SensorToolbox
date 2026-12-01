@echo off
rem Shared environment setup for the root scripts. Not meant to be run on its own.
rem Resolves the pinned JDK 21, the Android SDK, adb and apksigner. Machine-specific
rem overrides go into the git-ignored build-local.bat (see build-local.example.bat).

rem Remove source files that older versions of this project had and this one no longer has.
rem They stay behind when a new version is unpacked over the old folder and then break the
rem build. Only the exact paths listed in tools\obsolete.txt are touched.
if exist "tools\obsolete.txt" for /f "usebackq eol=# delims=" %%F in ("tools\obsolete.txt") do if exist "%%F" (echo Removing obsolete file %%F& del /q "%%F")
rem Start the checks below from a clean error level, whatever the clean-up did.
ver >nul

set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
if exist "build-local.bat" call "build-local.bat"
if errorlevel 1 goto :localfail

if not exist "%JAVA_HOME%\bin\java.exe" goto :nojava
"%JAVA_HOME%\bin\java.exe" -XshowSettings:properties -version 2>&1 | findstr /R /C:"java.specification.version = 21$" >nul
if errorlevel 1 goto :wrongjava
set "PATH=%JAVA_HOME%\bin;%PATH%"

if not defined ANDROID_HOME if defined ANDROID_SDK_ROOT set "ANDROID_HOME=%ANDROID_SDK_ROOT%"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if not exist "%ANDROID_HOME%\platforms" goto :nosdk

if not defined ADB set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if defined APK_SIGNER goto :done
rem Newest installed Build Tools; set APK_SIGNER in build-local.bat to pin a tested version.
for /f "delims=" %%D in ('dir /b /ad /o:n "%ANDROID_HOME%\build-tools" 2^>nul') do set "APK_SIGNER=%ANDROID_HOME%\build-tools\%%D\apksigner.bat"
:done
exit /b 0

:localfail
echo ERROR: build-local.bat reported an error.
exit /b 1
:nojava
echo ERROR: No JDK found at JAVA_HOME:
echo   %JAVA_HOME%
echo Install Android Studio or set JAVA_HOME to a JDK 21 in build-local.bat.
exit /b 1
:wrongjava
echo ERROR: This pinned build profile requires JDK 21. Found:
"%JAVA_HOME%\bin\java.exe" -version
echo Set JAVA_HOME to a JDK 21 in build-local.bat.
exit /b 1
:nosdk
echo ERROR: Android SDK not found at:
echo   %ANDROID_HOME%
echo Install it with Android Studio or set ANDROID_HOME in build-local.bat.
exit /b 1
