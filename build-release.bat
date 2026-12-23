@echo off
setlocal EnableExtensions EnableDelayedExpansion

rem Build release artifacts:
rem   .\build\                 staging directory
rem   .\subtitle-finder.tar.gz standalone app layout (including webapp\)
rem   .\subtitle-finder.zip    same layout, zip format

set "EXIT_CODE=1"
set "SCRIPT_DIR=%~dp0"
if "%SCRIPT_DIR:~-1%"=="\" set "SCRIPT_DIR=%SCRIPT_DIR:~0,-1%"
set "ROOT_DIR=%SCRIPT_DIR%"
set "BUILD_DIR=%ROOT_DIR%\build"
set "APP_DIR=%BUILD_DIR%\app"

where npm >NUL 2>&1
if errorlevel 1 (
    echo ERROR: npm not found in PATH
    goto :done
)
where tar >NUL 2>&1
if errorlevel 1 (
    echo ERROR: tar not found in PATH
    goto :done
)

if not defined MVN_CMD (
    for /f "delims=" %%I in ('where mvn.cmd 2^>NUL') do if not defined MVN_CMD set "MVN_CMD=%%I"
    if not defined MVN_CMD if defined MAVEN_HOME if exist "%MAVEN_HOME%\bin\mvn.cmd" set "MVN_CMD=%MAVEN_HOME%\bin\mvn.cmd"
    if not defined MVN_CMD if defined M2_HOME if exist "%M2_HOME%\bin\mvn.cmd" set "MVN_CMD=%M2_HOME%\bin\mvn.cmd"
)
if not defined MVN_CMD (
    echo ERROR: Maven not found; set MVN_CMD or MAVEN_HOME
    goto :done
)
if not exist "%MVN_CMD%" (
    echo ERROR: MVN_CMD does not exist: %MVN_CMD%
    goto :done
)

echo [1/4] Preparing build directory
if exist "%BUILD_DIR%" (
    rmdir /S /Q "%BUILD_DIR%"
    if errorlevel 1 (
        echo ERROR: failed to remove %BUILD_DIR%
        goto :done
    )
)
if exist "%ROOT_DIR%\subtitle-finder.tar.gz" del /F /Q "%ROOT_DIR%\subtitle-finder.tar.gz" >NUL 2>&1
if exist "%ROOT_DIR%\subtitle-finder.zip" del /F /Q "%ROOT_DIR%\subtitle-finder.zip" >NUL 2>&1
mkdir "%APP_DIR%\lib" "%APP_DIR%\database" "%APP_DIR%\downloaded" "%APP_DIR%\logs" "%APP_DIR%\run"
if errorlevel 1 (
    echo ERROR: failed to create build directory
    goto :done
)

echo [2/4] Building frontend
pushd "%ROOT_DIR%\subtitle-finder"
if errorlevel 1 (
    echo ERROR: frontend directory not found: %ROOT_DIR%\subtitle-finder
    goto :done
)
call npm ci
if errorlevel 1 (
    echo npm ci failed, trying npm install
    call npm install
)
if errorlevel 1 (
    popd
    echo ERROR: frontend dependency install failed
    goto :done
)
call npm run build
if errorlevel 1 (
    popd
    echo ERROR: frontend build failed
    goto :done
)
popd
if not exist "%ROOT_DIR%\subtitle-finder\dist\index.html" (
    echo ERROR: frontend build did not produce dist\index.html
    goto :done
)

echo [3/4] Building backend
pushd "%ROOT_DIR%\backend"
if errorlevel 1 (
    echo ERROR: backend directory not found: %ROOT_DIR%\backend
    goto :done
)
call "%MVN_CMD%" -q -B -DskipTests clean package
if errorlevel 1 (
    popd
    echo ERROR: Maven package failed
    goto :done
)
call "%MVN_CMD%" -q -B dependency:copy-dependencies "-DoutputDirectory=%APP_DIR%\lib"
if errorlevel 1 (
    popd
    echo ERROR: Maven dependency copy failed
    goto :done
)
copy /Y "%ROOT_DIR%\backend\target\*.jar" "%APP_DIR%\lib\" >NUL
if errorlevel 1 (
    popd
    echo ERROR: failed to copy backend jar to %APP_DIR%\lib
    goto :done
)
popd
if not exist "%APP_DIR%\lib\*.jar" (
    echo ERROR: no jar files in %APP_DIR%\lib
    goto :done
)

echo [4/4] Assembling release package
xcopy /E /I /Y "%ROOT_DIR%\backend\src\main\bin" "%APP_DIR%\bin" >NUL
if errorlevel 1 (
    echo ERROR: failed to copy bin directory
    goto :done
)
xcopy /E /I /Y "%ROOT_DIR%\backend\src\main\conf" "%APP_DIR%\conf" >NUL
if errorlevel 1 (
    echo ERROR: failed to copy conf directory
    goto :done
)
if exist "%APP_DIR%\webapp" rmdir /S /Q "%APP_DIR%\webapp" >NUL 2>&1
xcopy /E /I /Y "%ROOT_DIR%\subtitle-finder\dist" "%APP_DIR%\webapp" >NUL
if errorlevel 1 (
    echo ERROR: failed to copy frontend dist to webapp
    goto :done
)
pushd "%APP_DIR%"
tar -czf "%ROOT_DIR%\subtitle-finder.tar.gz" .
if errorlevel 1 (
    popd
    echo ERROR: failed to create subtitle-finder.tar.gz
    goto :done
)
tar -a -cf "%ROOT_DIR%\subtitle-finder.zip" .
if errorlevel 1 (
    popd
    echo ERROR: failed to create subtitle-finder.zip
    goto :done
)
popd

if not exist "%ROOT_DIR%\subtitle-finder.tar.gz" (
    echo ERROR: subtitle-finder.tar.gz was not generated
    goto :done
)
if not exist "%ROOT_DIR%\subtitle-finder.zip" (
    echo ERROR: subtitle-finder.zip was not generated
    goto :done
)

echo Created:
echo   %ROOT_DIR%\subtitle-finder.tar.gz
echo   %ROOT_DIR%\subtitle-finder.zip
set "EXIT_CODE=0"

:done
endlocal & exit /b %EXIT_CODE%
