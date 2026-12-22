@echo off
setlocal EnableExtensions EnableDelayedExpansion

set "APP_NAME=subtitle-finder"
if not defined MAIN_CLASS set "MAIN_CLASS=org.dreamwork.tools.subtitles.finder.SubtitleDownloader"

set "BIN_DIR=%~dp0"
if "%BIN_DIR:~-1%"=="\" set "BIN_DIR=%BIN_DIR:~0,-1%"
for %%I in ("%BIN_DIR%\..") do set "APP_HOME=%%~fI"

if not defined LIB_DIR set "LIB_DIR=%APP_HOME%\lib"
if not defined LOG_DIR set "LOG_DIR=%APP_HOME%\logs"
if not defined RUN_DIR set "RUN_DIR=%APP_HOME%\run"
if not defined PID_FILE set "PID_FILE=%RUN_DIR%\%APP_NAME%.pid"
if not defined CONSOLE_LOG set "CONSOLE_LOG=%LOG_DIR%\%APP_NAME%.out"
if not defined CONSOLE_ERR_LOG set "CONSOLE_ERR_LOG=%LOG_DIR%\%APP_NAME%.err"
if not defined STOP_TIMEOUT set "STOP_TIMEOUT=30"
if not defined JAVA_OPTS set "JAVA_OPTS=-Xms128m -Xmx512m"
if not defined SHUTDOWN_HOSTS_FILE set "SHUTDOWN_HOSTS_FILE=%RUN_DIR%\shutdown-hosts"

if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA=%JAVA_HOME%\bin\java.exe"
if not defined JAVA (
    for /f "delims=" %%I in ('where java.exe 2^>nul') do (
        if not defined JAVA set "JAVA=%%I"
    )
)
if not defined JAVA (
    echo ERROR: java.exe not found, set JAVA_HOME or JAVA
    exit /b 1
)
if not exist "%JAVA%" (
    echo ERROR: java executable not found: %JAVA%
    exit /b 1
)

if defined APP_CLASSPATH (
    set "CLASSPATH=%APP_CLASSPATH%"
) else (
    if exist "%LIB_DIR%" (
        set "CLASSPATH=%LIB_DIR%\*"
    ) else (
        echo ERROR: classpath directory not found: %LIB_DIR% - set APP_CLASSPATH to override
        exit /b 1
    )
)

call :prepare_dsi_opts
if errorlevel 1 exit /b 1

if "%~1"=="" goto :usage
set "ACTION=%~1"
shift
set "EXTRA_ARGS="

:collect_args
if "%~1"=="" goto :args_collected
set "EXTRA_ARGS=!EXTRA_ARGS! %1"
shift
goto :collect_args

:args_collected
if /I "%ACTION%"=="start" goto :do_start
if /I "%ACTION%"=="stop" goto :do_stop
if /I "%ACTION%"=="restart" goto :do_restart
if /I "%ACTION%"=="status" goto :do_status
if /I "%ACTION%"=="run" goto :do_run
if /I "%ACTION%"=="help" goto :do_help
if /I "%ACTION%"=="--help" goto :do_app_help
if /I "%ACTION%"=="-h" goto :do_app_help
rem Unknown args are passed through to the application, e.g. -V
set "EXTRA_ARGS=%ACTION%!EXTRA_ARGS!"
goto :do_run

:do_help
call :usage
exit /b 0

:do_app_help
set "EXTRA_ARGS=--help !EXTRA_ARGS!"
call :run_app
exit /b %errorlevel%

:do_start
call :start_app
exit /b %errorlevel%

:do_stop
call :stop_app
exit /b %errorlevel%

:do_restart
call :restart_app
exit /b %errorlevel%

:do_status
call :status_app
exit /b %errorlevel%

:do_run
call :run_app
exit /b %errorlevel%

:start_app
call :get_pid
if defined PID (
    call :is_pid_running "!PID!"
    if not errorlevel 1 (
        echo %APP_NAME% is already running, pid !PID!
        exit /b 1
    )
)
if exist "%PID_FILE%" del /F /Q "%PID_FILE%" >NUL 2>&1

if not exist "%LOG_DIR%" mkdir "%LOG_DIR%" >NUL 2>&1
if errorlevel 1 (
    echo ERROR: cannot create log directory: %LOG_DIR%
    exit /b 1
)
if not exist "%RUN_DIR%" mkdir "%RUN_DIR%" >NUL 2>&1
if errorlevel 1 (
    echo ERROR: cannot create run directory: %RUN_DIR%
    exit /b 1
)

set "SF_JAVA=%JAVA%"
set "SF_JAVA_OPTS=%JAVA_OPTS%"
set "SF_DSI_OPTS=%DSI_OPTS%"
set "SF_CLASSPATH=%CLASSPATH%"
set "SF_MAIN_CLASS=%MAIN_CLASS%"
set "SF_EXTRA_ARGS=!EXTRA_ARGS!"
set "SF_BIN_DIR=%BIN_DIR%"
set "SF_PID_FILE=%PID_FILE%"
set "SF_OUT_LOG=%CONSOLE_LOG%"
set "SF_ERR_LOG=%CONSOLE_ERR_LOG%"

powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $cpArg = '-cp ' + [char]34 + $env:SF_CLASSPATH + [char]34; $arg = (($env:SF_JAVA_OPTS + ' ' + $env:SF_DSI_OPTS + ' ' + $cpArg + ' ' + $env:SF_MAIN_CLASS + ' ' + $env:SF_EXTRA_ARGS).Trim()); $p = Start-Process -FilePath $env:SF_JAVA -ArgumentList $arg -WorkingDirectory $env:SF_BIN_DIR -RedirectStandardOutput $env:SF_OUT_LOG -RedirectStandardError $env:SF_ERR_LOG -WindowStyle Hidden -PassThru; Set-Content -Path $env:SF_PID_FILE -Value $p.Id -Encoding ASCII"
if errorlevel 1 (
    echo ERROR: failed to launch %APP_NAME%
    exit /b 1
)

ping -n 2 127.0.0.1 >NUL
call :get_pid
if not defined PID (
    echo ERROR: failed to write pid file: %PID_FILE%
    exit /b 1
)
call :is_pid_running "!PID!"
if errorlevel 1 (
    if exist "%PID_FILE%" del /F /Q "%PID_FILE%" >NUL 2>&1
    echo ERROR: %APP_NAME% failed to start
    echo log: %CONSOLE_LOG%
    echo err: %CONSOLE_ERR_LOG%
    exit /b 1
)

echo %APP_NAME% started, pid !PID!
echo log: %CONSOLE_LOG%
exit /b 0

:stop_app
call :get_pid
if not defined PID (
    echo %APP_NAME% is not running
    exit /b 0
)
call :is_pid_running "!PID!"
if errorlevel 1 (
    echo %APP_NAME% is not running, removing stale pid file
    if exist "%PID_FILE%" del /F /Q "%PID_FILE%" >NUL 2>&1
    exit /b 0
)

set "STOP_PID=!PID!"
echo stopping %APP_NAME%, pid !STOP_PID! ...
cd /d "%BIN_DIR%"

set "SHUTDOWN_TMP_DIR="
if exist "%APP_HOME%\.embedded-httpd\tmp\.shutdown-port" set "SHUTDOWN_TMP_DIR=%APP_HOME%\.embedded-httpd\tmp"
if not defined SHUTDOWN_TMP_DIR if exist "%RUN_DIR%\.shutdown-port" set "SHUTDOWN_TMP_DIR=%RUN_DIR%"
if not defined SHUTDOWN_TMP_DIR if exist "%TEMP%\.shutdown-port" set "SHUTDOWN_TMP_DIR=%TEMP%"
if not defined SHUTDOWN_TMP_DIR (
    echo ERROR: .shutdown-port not found
    exit /b 1
)
set "SHUTDOWN_OPTS=-Djava.io.tmpdir="%SHUTDOWN_TMP_DIR%" -Djdk.net.hosts.file="%SHUTDOWN_HOSTS_FILE%""
"%JAVA%" %JAVA_OPTS% %SHUTDOWN_OPTS% -cp "%CLASSPATH%" %MAIN_CLASS% --shutdown
if errorlevel 1 (
    echo ERROR: shutdown command failed
    exit /b 1
)

set /a WAITED=0
:stop_wait
call :is_pid_running "!STOP_PID!"
if errorlevel 1 goto :stop_done
if %WAITED% GEQ %STOP_TIMEOUT% goto :stop_timeout
ping -n 2 127.0.0.1 >NUL
set /a WAITED+=1
goto :stop_wait

:stop_done
if exist "%PID_FILE%" del /F /Q "%PID_FILE%" >NUL 2>&1
echo %APP_NAME% stopped
exit /b 0

:stop_timeout
echo ERROR: %APP_NAME% did not stop within %STOP_TIMEOUT%s
exit /b 1

:restart_app
call :stop_app
if errorlevel 1 exit /b 1
call :start_app
exit /b %errorlevel%

:status_app
call :get_pid
if not defined PID (
    echo %APP_NAME% is not running
    exit /b 1
)
call :is_pid_running "!PID!"
if errorlevel 1 (
    if exist "%PID_FILE%" echo %APP_NAME% is not running, stale pid file: %PID_FILE%
    if not exist "%PID_FILE%" echo %APP_NAME% is not running
    exit /b 1
)
echo %APP_NAME% is running, pid !PID!
exit /b 0

:run_app
cd /d "%BIN_DIR%"
if errorlevel 1 exit /b 1
"%JAVA%" %JAVA_OPTS% %DSI_OPTS% -cp "%CLASSPATH%" %MAIN_CLASS% %EXTRA_ARGS%
exit /b %errorlevel%

:get_pid
set "PID="
if exist "%PID_FILE%" (
    for /f "usebackq tokens=1" %%A in ("%PID_FILE%") do set "PID=%%A"
)
exit /b 0

:is_pid_running
set "TEST_PID=%~1"
if not defined TEST_PID exit /b 1
tasklist /FI "PID eq %TEST_PID%" /NH 2>NUL | find /I "%TEST_PID%" >NUL
if errorlevel 1 exit /b 1
exit /b 0

:prepare_dsi_opts
if not exist "%RUN_DIR%" mkdir "%RUN_DIR%" >NUL 2>&1
if errorlevel 1 (
    echo ERROR: cannot create run directory: %RUN_DIR%
    exit /b 1
)
set "HOST_NAME=localhost"
for /f "delims=" %%H in ('hostname 2^>NUL') do set "HOST_NAME=%%H"
> "%SHUTDOWN_HOSTS_FILE%" echo 127.0.0.1 !HOST_NAME! localhost
if errorlevel 1 (
    echo ERROR: cannot write %SHUTDOWN_HOSTS_FILE%
    exit /b 1
)
rem DSI's --shutdown client uses InetAddress.getLocalHost(); force loopback.
set "DSI_OPTS=-Djava.io.tmpdir="%RUN_DIR%" -Djdk.net.hosts.file="%SHUTDOWN_HOSTS_FILE%""
exit /b 0

:usage
echo Usage: %~nx0 {start^|stop^|restart^|status^|run^|help} [args...]
echo.
echo Commands:
echo   start [args...]     Start %APP_NAME% in background
echo   stop                Stop %APP_NAME% via %MAIN_CLASS% --shutdown
echo   restart [args...]   Restart %APP_NAME%
echo   status              Show %APP_NAME% running status
echo   run [args...]       Run %APP_NAME% in foreground
echo   help                Show this script help
echo   --help, -h          Show application (DSI) help
echo   other args          Passed through to application, e.g. -V
echo.
echo Environment overrides:
echo   JAVA_HOME / JAVA    Java executable
echo   JAVA_OPTS           JVM options, default: %JAVA_OPTS%
echo   APP_CLASSPATH       Classpath override, default: %LIB_DIR%\*
echo   PID_FILE            PID file path, default: %PID_FILE%
echo   CONSOLE_LOG         Standard output log, default: %CONSOLE_LOG%
echo   CONSOLE_ERR_LOG     Standard error log, default: %CONSOLE_ERR_LOG%
echo   STOP_TIMEOUT        Seconds to wait for graceful shutdown, default: %STOP_TIMEOUT%
exit /b 1
