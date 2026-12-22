#!/usr/bin/env bash
# Run nginx and the Java backend together in one container.
set -euo pipefail

APP_SCRIPT=/opt/subtitle-finder/bin/subtitle-finder.sh

nginx -g 'daemon off;' &
NGINX_PID=$!

"$APP_SCRIPT" run &
APP_PID=$!

stop_all () {
    kill -TERM "$APP_PID" 2>/dev/null || true
    wait "$APP_PID" 2>/dev/null || true
    kill -QUIT "$NGINX_PID" 2>/dev/null || true
    wait "$NGINX_PID" 2>/dev/null || true
}

trap 'stop_all; exit 0' TERM INT

set +e
wait "$APP_PID"
STATUS=$?
set -e
stop_all
exit "$STATUS"
