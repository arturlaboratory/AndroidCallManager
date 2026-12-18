@echo off
setlocal EnableExtensions
cd /d "%~dp0"

set "TOOLS=%~dp0.tools"
set "JDK_DIR=%TOOLS%\jdk"
set "GRADLE_VER=8.7"
set "GRADLE_DIR=%TOOLS%\gradle-%GRADLE_VER%"
set "SDK_DIR=%TOOLS%\android-sdk"
set "SDKM=%SDK_DIR%\cmdline-tools\latest\bin\sdkmanager.bat"
set "PS=powershell -NoProfile -ExecutionPolicy Bypass -Command"
set "PSPRE=$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12;"

echo ==============================================
echo   Call Manager - automatic APK build
echo ==============================================
echo Working folder: %~dp0
echo (First run downloads about 1 GB - JDK, Gradle, Android SDK)
echo.

if not exist "%TOOLS%" mkdir "%TOOLS%"

rem ---------- 1. JDK 17 ----------
if exist "%JDK_DIR%\bin\java.exe" goto jdk_ok
echo [1/5] Downloading JDK 17...
%PS% "%PSPRE% Invoke-WebRequest -UseBasicParsing 'https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse' -OutFile '%TOOLS%\jdk.zip'"
if errorlevel 1 goto fail
%PS% "$ProgressPreference='SilentlyContinue'; Expand-Archive -Force '%TOOLS%\jdk.zip' '%TOOLS%\jdk_tmp'"
if errorlevel 1 goto fail
for /d %%D in ("%TOOLS%\jdk_tmp\*") do move "%%D" "%JDK_DIR%" >nul
rmdir /s /q "%TOOLS%\jdk_tmp" 2>nul
del "%TOOLS%\jdk.zip" 2>nul
if not exist "%JDK_DIR%\bin\java.exe" goto fail
:jdk_ok
echo [1/5] JDK 17 OK
set "JAVA_HOME=%JDK_DIR%"
set "PATH=%JAVA_HOME%\bin;%PATH%"

rem ---------- 2. Gradle ----------
if exist "%GRADLE_DIR%\bin\gradle.bat" goto gradle_ok
echo [2/5] Downloading Gradle %GRADLE_VER%...
%PS% "%PSPRE% Invoke-WebRequest -UseBasicParsing 'https://services.gradle.org/distributions/gradle-%GRADLE_VER%-bin.zip' -OutFile '%TOOLS%\gradle.zip'"
if errorlevel 1 goto fail
%PS% "$ProgressPreference='SilentlyContinue'; Expand-Archive -Force '%TOOLS%\gradle.zip' '%TOOLS%'"
if errorlevel 1 goto fail
del "%TOOLS%\gradle.zip" 2>nul
if not exist "%GRADLE_DIR%\bin\gradle.bat" goto fail
:gradle_ok
echo [2/5] Gradle OK

rem ---------- 3. Android command-line tools ----------
if exist "%SDKM%" goto cmdtools_ok
echo [3/5] Downloading Android command-line tools...
%PS% "%PSPRE% Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip' -OutFile '%TOOLS%\cmdtools.zip'"
if errorlevel 1 goto fail
%PS% "$ProgressPreference='SilentlyContinue'; Expand-Archive -Force '%TOOLS%\cmdtools.zip' '%SDK_DIR%\_tmp'"
if errorlevel 1 goto fail
mkdir "%SDK_DIR%\cmdline-tools" 2>nul
move "%SDK_DIR%\_tmp\cmdline-tools" "%SDK_DIR%\cmdline-tools\latest" >nul
rmdir /s /q "%SDK_DIR%\_tmp" 2>nul
del "%TOOLS%\cmdtools.zip" 2>nul
if not exist "%SDKM%" goto fail
:cmdtools_ok
echo [3/5] Android command-line tools OK

rem ---------- 4. SDK packages ----------
if exist "%SDK_DIR%\platforms\android-34\android.jar" if exist "%SDK_DIR%\build-tools\34.0.0" goto sdk_ok
echo [4/5] Accepting licenses and installing SDK packages...
(for /l %%i in (1,1,60) do @echo y) | call "%SDKM%" --sdk_root="%SDK_DIR%" --licenses >nul
call "%SDKM%" --sdk_root="%SDK_DIR%" "platform-tools" "platforms;android-34" "build-tools;34.0.0"
if errorlevel 1 goto fail
:sdk_ok
echo [4/5] Android SDK OK
set "ANDROID_HOME=%SDK_DIR%"
set "ANDROID_SDK_ROOT=%SDK_DIR%"

rem ---------- 5. Build ----------
echo [5/5] Building APK...
if exist local.properties del local.properties
call "%GRADLE_DIR%\bin\gradle.bat" --no-daemon --console=plain assembleDebug
if errorlevel 1 goto fail

if not exist "app\build\outputs\apk\debug\app-debug.apk" goto fail
copy /y "app\build\outputs\apk\debug\app-debug.apk" "%~dp0CallManager.apk" >nul

echo.
echo ==============================================
echo   DONE!  APK: %~dp0CallManager.apk
echo ==============================================
explorer /select,"%~dp0CallManager.apk"
pause
exit /b 0

:fail
echo.
echo ==============================================
echo   BUILD FAILED. See messages above.
echo   Tips: check internet connection, and keep this folder
echo   in a short path without spaces or non-Latin letters,
echo   for example C:\CallManager
echo ==============================================
pause
exit /b 1
