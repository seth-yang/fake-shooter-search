#!/usr/bin/env bash
# Build release artifacts:
#   ./build/                 staging directory
#   ./subtitle-finder.tar.gz standalone app layout (including webapp/)
#   ./subtitle-finder.zip    same layout, zip format for Windows users
set -euo pipefail

fail () {
    echo "ERROR: $*" >&2
    exit 1
}

require_command () {
    command -v "$1" >/dev/null 2>&1 || fail "$1 not found in PATH"
}

require_command npm
require_command tar

to_win_path () {
    local p="$1"
    if command -v cygpath >/dev/null 2>&1; then
        cygpath -w "$p"
    elif command -v wslpath >/dev/null 2>&1; then
        wslpath -w "$p"
    elif [[ "$p" =~ ^/mnt/([a-zA-Z])/(.*)$ ]]; then
        printf '%s:\\%s' "${BASH_REMATCH[1]^^}" "${BASH_REMATCH[2]//\//\\}"
    elif [[ "$p" =~ ^/([a-zA-Z])/(.*)$ ]]; then
        printf '%s:\\%s' "${BASH_REMATCH[1]^^}" "${BASH_REMATCH[2]//\//\\}"
    else
        printf '%s' "$p"
    fi
}

create_zip () {
    local archive="$1" dir="$2" bsdtar="" ver=""
    if command -v zip >/dev/null 2>&1; then
        ( cd "$dir" && zip -rq "$archive" . )
        return
    fi
    for candidate in tar tar.exe; do
        if command -v "$candidate" >/dev/null 2>&1; then
            ver="$("$candidate" --version 2>&1 || true)"
            case "$ver" in
                *[Bb][Ss][Dd][Tt][Aa][Rr]*)
                    bsdtar="$candidate"
                    break
                    ;;
            esac
        fi
    done
    if [ -n "$bsdtar" ]; then
        case "$bsdtar" in
            *.exe)
                local win_archive="$(to_win_path "$archive")"
                ( cd "$dir" && "$bsdtar" -a -cf "$win_archive" . )
                ;;
            *)
                "$bsdtar" -a -cf "$archive" -C "$dir" .
                ;;
        esac
    elif command -v powershell.exe >/dev/null 2>&1; then
        local win_dir="$(to_win_path "$dir")" win_archive="$(to_win_path "$archive")"
        powershell.exe -NoProfile -Command \
            "Compress-Archive -Path '$win_dir\*' -DestinationPath '$win_archive' -Force"
    else
        fail "zip not found; install zip to create $archive"
    fi
}

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$ROOT_DIR/build"
APP_DIR="$BUILD_DIR/app"

MVN_CMD="${MVN_CMD:-mvn}"
if ! command -v "$MVN_CMD" >/dev/null 2>&1; then
    if [ -n "${MAVEN_HOME:-}" ] && [ -x "$MAVEN_HOME/bin/mvn" ]; then
        MVN_CMD="$MAVEN_HOME/bin/mvn"
    elif [ -n "${M2_HOME:-}" ] && [ -x "$M2_HOME/bin/mvn" ]; then
        MVN_CMD="$M2_HOME/bin/mvn"
    else
        fail "Maven not found; set MVN_CMD or MAVEN_HOME"
    fi
fi

echo "[1/4] Preparing build directory"
rm -rf "$BUILD_DIR" "$ROOT_DIR/subtitle-finder.tar.gz" "$ROOT_DIR/subtitle-finder.zip"
mkdir -p "$APP_DIR/lib" "$APP_DIR/database" "$APP_DIR/downloaded" "$APP_DIR/logs" "$APP_DIR/run"

echo "[2/4] Building frontend"
(
    cd "$ROOT_DIR/subtitle-finder"
    npm ci || npm install
    npm run build
)
[ -f "$ROOT_DIR/subtitle-finder/dist/index.html" ] || fail "frontend build did not produce dist/index.html"

echo "[3/4] Building backend"
(
    cd "$ROOT_DIR/backend"
    "$MVN_CMD" -q -B -DskipTests clean package
    "$MVN_CMD" -q -B dependency:copy-dependencies -DoutputDirectory="$APP_DIR/lib"
    cp "$ROOT_DIR"/backend/target/*.jar "$APP_DIR/lib/"
)

echo "[4/4] Assembling release package"
cp -R "$ROOT_DIR/backend/src/main/bin" "$APP_DIR/bin"
cp -R "$ROOT_DIR/backend/src/main/conf" "$APP_DIR/conf"
rm -rf "$APP_DIR/webapp"
cp -R "$ROOT_DIR/subtitle-finder/dist" "$APP_DIR/webapp"
tar -czf "$ROOT_DIR/subtitle-finder.tar.gz" -C "$APP_DIR" .
create_zip "$ROOT_DIR/subtitle-finder.zip" "$APP_DIR"

echo "Created:"
echo "  $ROOT_DIR/subtitle-finder.tar.gz"
echo "  $ROOT_DIR/subtitle-finder.zip"
