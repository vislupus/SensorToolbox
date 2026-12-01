@echo off
rem Builds the debug variant, installs it on the connected phone or emulator and starts it.
rem The debug build uses application ID com.vislupus.toolbox.debug, so it never touches
rem the signed release or its data.
setlocal EnableExtensions DisableDelayedExpansion
pushd "%~dp0" || exit /b 1

set "APK=app\build\outputs\apk\debug\app-debug.apk"
set "COMPONENT=com.vislupus.toolbox.debug/com.vislupus.toolbox.MainActivity"

call "tools\env.bat"
if errorlevel 1 goto :fail
call "tools\device.bat"
if errorlevel 1 goto :fail

if exist "%APK%" del /q "%APK%"
if exist "%APK%" goto :fail
call gradlew.bat assembleDebug --no-configuration-cache
if errorlevel 1 goto :fail
if not exist "%APK%" goto :fail

"%ADB%" -s "%ANDROID_SERIAL%" install -r "%APK%"
if errorlevel 1 goto :fail
"%ADB%" -s "%ANDROID_SERIAL%" shell am start -n "%COMPONENT%"
if errorlevel 1 goto :fail
echo DEBUG BUILD INSTALLED AND STARTED.
set "RC=0"
goto :done

:fail
echo RUN FAILED - review the output above.
set "RC=1"
:done
popd
if /I not "%~1"=="/nopause" pause
exit /b %RC%
