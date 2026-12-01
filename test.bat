@echo off
rem Static analysis (Android lint, release variant) and JVM unit tests. No device needed.
setlocal EnableExtensions DisableDelayedExpansion
pushd "%~dp0" || exit /b 1

call "tools\env.bat"
if errorlevel 1 goto :fail
call gradlew.bat --version
if errorlevel 1 goto :fail
call gradlew.bat :app:lintRelease :app:testDebugUnitTest --no-configuration-cache
if errorlevel 1 goto :fail
echo CHECKS PASSED. Lint report: app\build\reports\lint-results-release.html
set "RC=0"
goto :done

:fail
echo CHECKS FAILED - review the output above.
set "RC=1"
:done
popd
if /I not "%~1"=="/nopause" pause
exit /b %RC%
