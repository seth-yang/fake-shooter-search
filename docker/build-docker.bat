@echo off
setlocal EnableExtensions EnableDelayedExpansion

rem One-shot build: build backend and frontend, then build Docker image.
rem By default the current checkout is used; set CLONE_MODE=clone to clone into a temporary directory.
rem Override with environment variables:
rem   CLONE_MODE=auto^|local^|clone, REPO_DIR, REPO_URL, BRANCH, IMAGE,
rem   MVN_CMD, MAVEN_HOME, JAVA_HOME, KEEP_WORKDIR

if not defined REPO_URL set "REPO_URL=https://github.com/seth-yang/fake-shooter-search.git"
if not defined BRANCH set "BRANCH=main"
if not defined IMAGE set "IMAGE=subtitle-finder:latest"
if not defined CLONE_MODE set "CLONE_MODE=auto"
if not defined KEEP_WORKDIR set "KEEP_WORKDIR=0"

set "EXIT_CODE=1"
set "BUILD_ID=%RANDOM%%RANDOM%%RANDOM%"
set "WORK_DIR="
set "SCRIPT_DIR=%~dp0"
if "%SCRIPT_DIR:~-1%"=="\" set "SCRIPT_DIR=%SCRIPT_DIR:~0,-1%"
for %%I in ("%SCRIPT_DIR%\..") do set "DEFAULT_REPO=%%~fI"
if not defined REPO_DIR set "REPO_DIR=%DEFAULT_REPO%"

if /I "%CLONE_MODE%"=="auto" (
    git -C "%REPO_DIR%" rev-parse --is-inside-work-tree >NUL 2>&1
    if errorlevel 1 (
        set "CLONE_MODE=clone"
    ) else (
        set "CLONE_MODE=local"
    )
)
if /I "%CLONE_MODE%"=="skip" set "CLONE_MODE=local"
if /I "%CLONE_MODE%"=="none" set "CLONE_MODE=local"
if /I "%CLONE_MODE%"=="fresh" set "CLONE_MODE=clone"
if /I "%CLONE_MODE%"=="force" set "CLONE_MODE=clone"
if /I not "%CLONE_MODE%"=="local" if /I not "%CLONE_MODE%"=="clone" (
    echo ERROR: invalid CLONE_MODE: %CLONE_MODE% ^(expected auto, local or clone^)
    goto :done
)

where npm >NUL 2>&1
if errorlevel 1 (
    echo ERROR: npm not found in PATH
    goto :done
)
where docker >NUL 2>&1
if errorlevel 1 (
    echo ERROR: docker not found in PATH
    goto :done
)
where tar >NUL 2>&1
if errorlevel 1 (
    echo ERROR: tar not found in PATH
    goto :done
)

if /I "%CLONE_MODE%"=="clone" (
    where git >NUL 2>&1
    if errorlevel 1 (
        echo ERROR: git not found in PATH
        goto :done
    )
)

if defined JAVA_HOME (
    if not exist "%JAVA_HOME%\bin\java.exe" (
        echo ERROR: JAVA_HOME does not point to a JDK/JRE: %JAVA_HOME%
        goto :done
    )
) else (
    where java >NUL 2>&1
    if errorlevel 1 (
        echo ERROR: java not found; set JAVA_HOME or add java to PATH
        goto :done
    )
)

if defined MVN_CMD (
    if not exist "%MVN_CMD%" (
        echo ERROR: MVN_CMD does not exist: %MVN_CMD%
        goto :done
    )
) else (
    for /f "delims=" %%I in ('where mvn.cmd 2^>NUL') do if not defined MVN_CMD set "MVN_CMD=%%I"
    if not defined MVN_CMD if defined MAVEN_HOME if exist "%MAVEN_HOME%\bin\mvn.cmd" set "MVN_CMD=%MAVEN_HOME%\bin\mvn.cmd"
    if not defined MVN_CMD if defined M2_HOME if exist "%M2_HOME%\bin\mvn.cmd" set "MVN_CMD=%M2_HOME%\bin\mvn.cmd"
)
if not defined MVN_CMD (
    echo ERROR: Maven not found; set MVN_CMD or MAVEN_HOME
    goto :done
)

set "SRC_DIR=%REPO_DIR%"
if /I "%CLONE_MODE%"=="clone" (
    set "WORK_DIR=%TEMP%\subtitle-finder-build-%BUILD_ID%"
    set "SRC_DIR=!WORK_DIR!\src"
    if exist "!WORK_DIR!" rmdir /S /Q "!WORK_DIR!" >NUL 2>&1
    echo [1/5] Cloning %REPO_URL% ^(%BRANCH%^)
    call git clone --depth 1 --branch "%BRANCH%" "%REPO_URL%" "!SRC_DIR!"
    if errorlevel 1 (
        echo ERROR: git clone failed
        goto :done
    )
) else (
    echo [1/5] Using local repository %SRC_DIR% ^(clone skipped^)
)

if not exist "%SRC_DIR%\docker\Dockerfile" (
    echo ERROR: not a subtitle-finder checkout: %SRC_DIR%
    goto :done
)
if not exist "%SRC_DIR%\backend\pom.xml" (
    echo ERROR: backend\pom.xml not found in %SRC_DIR%
    goto :done
)
if not exist "%SRC_DIR%\subtitle-finder\package.json" (
    echo ERROR: subtitle-finder\package.json not found in %SRC_DIR%
    goto :done
)

echo [2/6] Building frontend
pushd "%SRC_DIR%\subtitle-finder" >NUL
if errorlevel 1 (
    echo ERROR: frontend directory not found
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
if not exist "%SRC_DIR%\subtitle-finder\dist\index.html" (
    echo ERROR: frontend build did not produce dist\index.html
    goto :done
)

echo [3/6] Building backend
set "POM=%SRC_DIR%\backend\pom.xml"
set "LIB_DIR=%SRC_DIR%\backend\target\dist\lib"
call "%MVN_CMD%" -f "%POM%" -DskipTests clean package
if errorlevel 1 (
    echo ERROR: Maven package failed
    goto :done
)
call "%MVN_CMD%" -f "%POM%" "-DoutputDirectory=%LIB_DIR%" dependency:copy-dependencies
if errorlevel 1 (
    echo ERROR: Maven dependency copy failed
    goto :done
)
for %%J in ("%SRC_DIR%\backend\target\*.jar") do copy /Y "%%~fJ" "%LIB_DIR%\" >NUL
if not exist "%LIB_DIR%\*.jar" (
    echo ERROR: no jar files in %LIB_DIR%
    goto :done
)

echo [4/6] Packaging release tarballs
set "APP_STAGE=%SRC_DIR%\build\app"
if exist "%APP_STAGE%" rmdir /S /Q "%APP_STAGE%" >NUL 2>&1
mkdir "%APP_STAGE%\lib" "%APP_STAGE%\database" "%APP_STAGE%\downloaded" "%APP_STAGE%\logs" "%APP_STAGE%\run" >NUL 2>&1
xcopy /E /I /Y "%SRC_DIR%\backend\src\main\bin" "%APP_STAGE%\bin" >NUL
xcopy /E /I /Y "%SRC_DIR%\backend\src\main\conf" "%APP_STAGE%\conf" >NUL
for %%J in ("%LIB_DIR%\*.jar") do copy /Y "%%~fJ" "%APP_STAGE%\lib\" >NUL
pushd "%APP_STAGE%"
tar -czf "%SRC_DIR%\subtitle-finder.tar.gz" .
if errorlevel 1 (
    popd
    echo ERROR: failed to package subtitle-finder.tar.gz
    goto :done
)
popd
pushd "%SRC_DIR%\subtitle-finder\dist"
tar -czf "%SRC_DIR%\subtitle-finder-frontend.tar.gz" .
if errorlevel 1 (
    popd
    echo ERROR: failed to package subtitle-finder-frontend.tar.gz
    goto :done
)
popd
if not exist "%SRC_DIR%\subtitle-finder.tar.gz" (
    echo ERROR: subtitle-finder.tar.gz was not generated
    goto :done
)
if not exist "%SRC_DIR%\subtitle-finder-frontend.tar.gz" (
    echo ERROR: subtitle-finder-frontend.tar.gz was not generated
    goto :done
)

echo [5/6] Building Docker image %IMAGE%
call docker build --file "%SRC_DIR%\docker\Dockerfile" --tag "%IMAGE%" "%SRC_DIR%"
if errorlevel 1 (
    echo ERROR: docker build failed
    goto :done
)

echo [6/6] Done: %IMAGE%
set "EXIT_CODE=0"

:done
if defined WORK_DIR (
    if /I "%KEEP_WORKDIR%"=="1" (
        echo Work directory kept: %WORK_DIR%
    ) else (
        if exist "%WORK_DIR%" rmdir /S /Q "%WORK_DIR%" >NUL 2>&1
    )
)
endlocal & exit /b %EXIT_CODE%
