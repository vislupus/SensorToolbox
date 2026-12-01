@echo off
rem Installs the already built and verified dist\SensorToolbox.apk as an update (data is kept).
rem Never uninstalls and never clears data: on a signature mismatch or downgrade it stops.
setlocal EnableExtensions DisableDelayedExpansion
pushd "%~dp0" || exit /b 1

call "tools\env.bat"
if errorlevel 1 goto :fail
if not exist "dist\SensorToolbox.apk" goto :noapk
call "tools\device.bat"
if errorlevel 1 goto :fail

"%ADB%" -s "%ANDROID_SERIAL%" install -r "dist\SensorToolbox.apk"
if errorlevel 1 goto :installfail
echo RELEASE INSTALLED.
set "RC=0"
goto :done

:noapk
echo ERROR: dist\SensorToolbox.apk does not exist. Run build-release.bat first.
goto :fail
:installfail
echo ERROR: adb could not install the APK. If the message mentions a signature mismatch,
echo a version downgrade or an incompatible ABI, stop here: do not uninstall the app or
echo clear its data to force the install. See README.md, "Updating".
:fail
echo INSTALL FAILED - review the output above.
set "RC=1"
:done
popd
if /I not "%~1"=="/nopause" pause
exit /b %RC%
