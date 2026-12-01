@echo off
rem One-click signed release build: just double-click. Nothing has to be configured.
rem On the first run a release key is created automatically in the "signing" folder of this
rem project. Result: dist\app-release.apk, copied there only after every check has passed.
rem For scripts: "build-release.bat /nopause".
setlocal EnableExtensions DisableDelayedExpansion
pushd "%~dp0" || exit /b 1

set "APP_ID=com.vislupus.toolbox"
set "OUT=app\build\outputs\apk\release"
set "APK=%OUT%\app-release.apk"
set "VERIFY=%OUT%\app-release.verify.txt"
set "BADGING=%OUT%\app-release.badging.txt"
set "DIGEST_FILE=signing\release-cert-sha256.txt"

call "tools\env.bat"
if errorlevel 1 goto :fail
if not exist "gradlew.bat" goto :fail
if not defined APK_SIGNER goto :nosigner
if not exist "%APK_SIGNER%" goto :nosigner
for %%I in ("%APK_SIGNER%") do set "AAPT2=%%~dpIaapt2.exe"
if not exist "%AAPT2%" goto :noaapt

rem A stale APK must never be mistaken for the result of this build.
if exist "%APK%" del /q "%APK%"
if exist "%APK%" goto :fail

rem Gradle creates the release key on the first run and signs with it (see app\build.gradle.kts).
call gradlew.bat assembleRelease --no-configuration-cache
if errorlevel 1 goto :fail
if not exist "%APK%" goto :unsigned

rem The fingerprint recorded when the key was created is what every later build must match.
if not exist "%DIGEST_FILE%" goto :nodigest
set "EXPECTED_CERT_SHA256="
set /p EXPECTED_CERT_SHA256=<"%DIGEST_FILE%"
if not defined EXPECTED_CERT_SHA256 goto :nodigest
powershell -NoProfile -Command "if ($env:EXPECTED_CERT_SHA256 -notmatch '^[0-9a-fA-F]{64}$') { exit 1 }"
if errorlevel 1 goto :nodigest

call "%APK_SIGNER%" verify --verbose --print-certs "%APK%" > "%VERIFY%" 2>&1
if errorlevel 1 goto :verifyfail
type "%VERIFY%"
findstr /I /L /C:"Signer #1 certificate SHA-256 digest: %EXPECTED_CERT_SHA256%" "%VERIFY%" >nul
if errorlevel 1 goto :wrongcert

"%AAPT2%" dump badging "%APK%" > "%BADGING%" 2>&1
if errorlevel 1 goto :badgingfail
findstr /L /C:"package: name='%APP_ID%' " "%BADGING%" >nul
if errorlevel 1 goto :wrongid
rem The app is pure Kotlin: any native library means an unexpected dependency crept in.
findstr /B /L /C:"native-code:" "%BADGING%" >nul
if not errorlevel 1 goto :hasnative

if not exist "dist" mkdir "dist"
if not exist "dist" goto :fail
copy /y "%APK%" "dist\app-release.apk" >nul
if errorlevel 1 goto :fail

echo.
echo ---------------------------------------------------------------
findstr /B /L /C:"package:" "%BADGING%"
echo ABI: universal (no native libraries)
for %%I in ("dist\app-release.apk") do echo APK: %%~fI
for %%I in ("dist\app-release.apk") do echo Size: %%~zI bytes
powershell -NoProfile -Command "'Size: {0:N3} MiB' -f ((Get-Item 'dist\app-release.apk').Length / 1MB)"
certutil -hashfile "dist\app-release.apk" SHA256
if errorlevel 1 goto :fail
echo.
echo BUILD SUCCESS - signature and identity verified; runtime tests are separate.
echo Install it on a connected phone with install-release.bat.
echo Keep a private backup of the "signing" folder: it is the only key for future updates.
set "RC=0"
goto :done

:nosigner
echo ERROR: apksigner.bat was not found. Install "Android SDK Build-Tools" in the
echo Android Studio SDK Manager, then run this script again.
goto :fail
:noaapt
echo ERROR: aapt2.exe was not found next to apksigner.bat:
echo   %AAPT2%
goto :fail
:nodigest
echo ERROR: %DIGEST_FILE% is missing or damaged.
echo It is written automatically together with the release key. If you deleted it,
echo delete nothing else and run this script again; it is recreated from the key.
goto :fail
:unsigned
echo ERROR: Expected signed release APK not found:
echo   %APK%
goto :fail
:verifyfail
type "%VERIFY%"
echo ERROR: apksigner could not verify the APK.
goto :fail
:wrongcert
echo ERROR: The APK is not signed with the key recorded in %DIGEST_FILE%.
echo The APK was NOT copied to dist. Restore the original "signing" folder from backup.
goto :fail
:badgingfail
type "%BADGING%"
echo ERROR: aapt2 could not read the APK.
goto :fail
:wrongid
echo ERROR: The APK does not have application ID %APP_ID%.
goto :fail
:hasnative
echo ERROR: The APK unexpectedly contains native libraries. Review dependencies and ABIs.
goto :fail

:fail
echo.
echo BUILD FAILED - review the output above. No new release is certified.
set "RC=1"
:done
popd
if /I not "%~1"=="/nopause" pause
exit /b %RC%
