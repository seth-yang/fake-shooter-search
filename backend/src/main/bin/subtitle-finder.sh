#!/usr/bin/env bash
# subtitle-finder 管理脚本：start | stop | restart | status | run

APP_NAME="subtitle-finder"
MAIN_CLASS="${MAIN_CLASS:-org.dreamwork.tools.subtitles.finder.SubtitleDownloader}"

BIN_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_HOME="$(cd "$BIN_DIR/.." && pwd)"
LIB_DIR="${LIB_DIR:-$APP_HOME/lib}"
LOG_DIR="${LOG_DIR:-$APP_HOME/logs}"
RUN_DIR="${RUN_DIR:-$APP_HOME/run}"
PID_FILE="${PID_FILE:-$RUN_DIR/$APP_NAME.pid}"
CONSOLE_LOG="${CONSOLE_LOG:-$LOG_DIR/$APP_NAME.out}"
STOP_TIMEOUT="${STOP_TIMEOUT:-30}"

JAVA_OPTS="${JAVA_OPTS:--Xms128m -Xmx512m}"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVA="$JAVA_HOME/bin/java"
elif [ -n "${JAVA:-}" ]; then
    :
else
    JAVA="$(command -v java 2>/dev/null || true)"
fi

if [ -z "${JAVA:-}" ] || [ ! -x "$JAVA" ]; then
    echo "ERROR: java executable not found, set JAVA_HOME or JAVA" >&2
    exit 1
fi

if [ -n "${APP_CLASSPATH:-}" ]; then
    CLASSPATH="$APP_CLASSPATH"
elif [ -d "$LIB_DIR" ]; then
    CLASSPATH="$LIB_DIR/*"
else
    echo "ERROR: classpath directory not found: $LIB_DIR (set APP_CLASSPATH to override)" >&2
    exit 1
fi

SHUTDOWN_HOSTS_FILE="$RUN_DIR/shutdown-hosts"
DSI_OPTS=()

prepare_dsi_opts () {
    mkdir -p "$RUN_DIR" || return 1
    local host_name
    host_name="$(hostname 2>/dev/null || echo localhost)"
    printf '127.0.0.1 %s localhost\n' "$host_name" > "$SHUTDOWN_HOSTS_FILE" || return 1
    # DSI's --shutdown client uses InetAddress.getLocalHost(); force it to loopback,
    # because the shutdown server only binds 127.0.0.1.
    DSI_OPTS=("-Djava.io.tmpdir=$RUN_DIR" "-Djdk.net.hosts.file=$SHUTDOWN_HOSTS_FILE")
}

prepare_dsi_opts || exit 1

read_pid() {
    if [ -f "$PID_FILE" ]; then
        tr -d '[:space:]' < "$PID_FILE" 2>/dev/null
    fi
}

is_running() {
    local pid
    pid="$(read_pid)"
    [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null
}

find_shutdown_tmpdir() {
    local dir file mtime latest_dir="" latest_time=-1
    for dir in "$APP_HOME/.embedded-httpd/tmp" "$RUN_DIR" "${TMPDIR:-/tmp}"; do
        file="$dir/.shutdown-port"
        [ -f "$file" ] || continue
        mtime="$(stat -c %Y "$file" 2>/dev/null || stat -f %m "$file" 2>/dev/null || echo 0)"
        if [ -z "$latest_dir" ] || [ "$mtime" -gt "$latest_time" ]; then
            latest_dir="$dir"
            latest_time="$mtime"
        fi
    done
    printf '%s' "$latest_dir"
}

start_app() {
    local pid
    if is_running; then
        pid="$(read_pid)"
        echo "$APP_NAME is already running (pid $pid)"
        return 1
    fi
    rm -f "$PID_FILE"

    mkdir -p "$LOG_DIR" "$RUN_DIR" || return 1
    cd "$BIN_DIR" || return 1

    nohup "$JAVA" $JAVA_OPTS "${DSI_OPTS[@]}" -cp "$CLASSPATH" "$MAIN_CLASS" "$@" >> "$CONSOLE_LOG" 2>&1 < /dev/null &
    pid=$!
    echo "$pid" > "$PID_FILE"

    sleep 1
    if kill -0 "$pid" 2>/dev/null; then
        echo "$APP_NAME started (pid $pid)"
        echo "log: $CONSOLE_LOG"
        return 0
    fi

    rm -f "$PID_FILE"
    echo "ERROR: $APP_NAME failed to start, see $CONSOLE_LOG" >&2
    if [ -s "$CONSOLE_LOG" ]; then
        tail -n 20 "$CONSOLE_LOG" >&2
    fi
    return 1
}

stop_app() {
    local pid rc waited timeout shutdown_tmp_dir
    local -a shutdown_opts
    pid="$(read_pid)"
    if [ -z "$pid" ]; then
        echo "$APP_NAME is not running"
        return 0
    fi
    if ! kill -0 "$pid" 2>/dev/null; then
        echo "$APP_NAME is not running (removing stale pid file)"
        rm -f "$PID_FILE"
        return 0
    fi

    echo "stopping $APP_NAME (pid $pid) ..."
    cd "$BIN_DIR" || return 1

    shutdown_tmp_dir="$(find_shutdown_tmpdir)"
    if [ -z "$shutdown_tmp_dir" ]; then
        echo "ERROR: .shutdown-port not found in $APP_HOME/.embedded-httpd/tmp, $RUN_DIR or ${TMPDIR:-/tmp}" >&2
        return 1
    fi
    shutdown_opts=("-Djava.io.tmpdir=$shutdown_tmp_dir" "-Djdk.net.hosts.file=$SHUTDOWN_HOSTS_FILE")
    "$JAVA" $JAVA_OPTS "${shutdown_opts[@]}" -cp "$CLASSPATH" "$MAIN_CLASS" --shutdown
    rc=$?
    if [ "$rc" -ne 0 ]; then
        echo "ERROR: shutdown command failed (exit $rc)" >&2
        return "$rc"
    fi

    waited=0
    timeout="$STOP_TIMEOUT"
    while kill -0 "$pid" 2>/dev/null && [ "$waited" -lt "$timeout" ]; do
        sleep 1
        waited=$((waited + 1))
    done

    if kill -0 "$pid" 2>/dev/null; then
        echo "ERROR: $APP_NAME did not stop within ${timeout}s" >&2
        return 1
    fi

    rm -f "$PID_FILE"
    echo "$APP_NAME stopped"
    return 0
}

restart_app() {
    stop_app || return $?
    start_app "$@"
}

status_app() {
    local pid
    pid="$(read_pid)"
    if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null; then
        echo "$APP_NAME is running (pid $pid)"
        return 0
    fi
    if [ -f "$PID_FILE" ]; then
        echo "$APP_NAME is not running (stale pid file: $PID_FILE)"
    else
        echo "$APP_NAME is not running"
    fi
    return 1
}

run_app() {
    cd "$BIN_DIR" || return 1
    exec "$JAVA" $JAVA_OPTS "${DSI_OPTS[@]}" -cp "$CLASSPATH" "$MAIN_CLASS" "$@"
}

usage() {
    cat <<EOF
Usage: $0 {start|stop|restart|status|run|help} [args...]

Commands:
  start [args...]     Start $APP_NAME in background
  stop                Stop $APP_NAME via $MAIN_CLASS --shutdown
  restart [args...]   Restart $APP_NAME
  status              Show $APP_NAME running status
  run [args...]       Run $APP_NAME in foreground
  help                Show this script help
  --help, -h          Show application (DSI) help
  other args          Passed through to the application (e.g. -V)

Environment overrides:
  JAVA_HOME / JAVA    Java executable
  JAVA_OPTS           JVM options (default: $JAVA_OPTS)
  APP_CLASSPATH       Classpath override (default: $LIB_DIR/*)
  PID_FILE            PID file path (default: $PID_FILE)
  CONSOLE_LOG         Standard output/error log (default: $CONSOLE_LOG)
  STOP_TIMEOUT        Seconds to wait for graceful shutdown (default: $STOP_TIMEOUT)
EOF
}

if [ $# -eq 0 ]; then
    usage
    exit 1
fi

case "${1:-}" in
    start)
        shift
        start_app "$@"
        ;;
    stop)
        stop_app
        ;;
    restart)
        shift
        restart_app "$@"
        ;;
    status)
        status_app
        ;;
    run)
        shift
        run_app "$@"
        ;;
    help)
        usage
        ;;
    --help|-h)
        run_app "$@"
        ;;
    *)
        # 未知参数一律透传给 DSI 主程序，例如 -V 或 --config 等
        run_app "$@"
        ;;
esac
