#!/usr/bin/env bash
# Build release artifacts:
#   ./build/                         staging directory
#   ./subtitle-finder.tar.gz         standalone app layout
#   ./subtitle-finder-frontend.tar.gz frontend dist contents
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

echo "[1/5] Preparing build directory"
rm -rf "$BUILD_DIR" "$ROOT_DIR/subtitle-finder.tar.gz" "$ROOT_DIR/subtitle-finder-frontend.tar.gz"
mkdir -p "$APP_DIR/lib" "$APP_DIR/database" "$APP_DIR/downloaded" "$APP_DIR/logs" "$APP_DIR/run"

echo "[2/5] Building frontend"
(
    cd "$ROOT_DIR/subtitle-finder"
    npm ci || npm install
    npm run build
)

echo "[3/5] Building backend"
(
    cd "$ROOT_DIR/backend"
    "$MVN_CMD" -q -B -DskipTests clean package
    "$MVN_CMD" -q -B dependency:copy-dependencies -DoutputDirectory="$APP_DIR/lib"
    cp "$ROOT_DIR"/backend/target/*.jar "$APP_DIR/lib/"
)

echo "[4/5] Assembling app package"
cp -R "$ROOT_DIR/backend/src/main/bin" "$APP_DIR/bin"
cp -R "$ROOT_DIR/backend/src/main/conf" "$APP_DIR/conf"
tar -czf "$ROOT_DIR/subtitle-finder.tar.gz" -C "$APP_DIR" .

echo "[5/5] Packaging frontend"
tar -czf "$ROOT_DIR/subtitle-finder-frontend.tar.gz" -C "$ROOT_DIR/subtitle-finder/dist" .

echo "Created:"
echo "  $ROOT_DIR/subtitle-finder.tar.gz"
echo "  $ROOT_DIR/subtitle-finder-frontend.tar.gz"
