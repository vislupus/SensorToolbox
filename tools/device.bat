@echo off
rem Picks the target device for adb. Not meant to be run on its own (needs ADB from env.bat).
rem Uses ANDROID_SERIAL when it is already set; otherwise requires exactly one ready device.

if not exist "%ADB%" goto :noadb
if defined ANDROID_SERIAL goto :done
set "DEVICE_COUNT=0"
for /f "skip=1 tokens=1,2" %%A in ('""%ADB%" devices"') do if "%%B"=="device" set /a DEVICE_COUNT+=1 & set "ANDROID_SERIAL=%%A"
if "%DEVICE_COUNT%"=="0" goto :nodevice
if not "%DEVICE_COUNT%"=="1" goto :manydevices
:done
echo Using device %ANDROID_SERIAL%
exit /b 0

:noadb
echo ERROR: adb not found at:
echo   %ADB%
echo Install "Android SDK Platform-Tools" in the SDK Manager or set ADB in build-local.bat.
exit /b 1
:nodevice
echo ERROR: No device is ready.
"%ADB%" devices -l
echo Connect the phone with USB debugging enabled and accept the prompt on its screen,
echo or start an emulator from Android Studio (Device Manager), then run this script again.
exit /b 1
:manydevices
set "ANDROID_SERIAL="
echo ERROR: More than one device is connected. Choose one:
"%ADB%" devices -l
echo Then run:  set ANDROID_SERIAL=^<serial^>  and start this script again from the same window.
exit /b 1
