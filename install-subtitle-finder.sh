#!/usr/bin/env bash
# One-line installer for subtitle-finder.
#   curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
#
# Downloads two GitHub Release archives:
#   subtitle-finder.tar.gz           prebuilt app layout (bin/conf/lib/...)
#   subtitle-finder-frontend.tar.gz  frontend dist contents
# then downloads docker-compose.yml and Docker files, builds the runtime image and starts it.
set -euo pipefail

REPO="seth-yang/fake-shooter-search"
BRANCH="${BRANCH:-main}"
RAW_BASE="${RAW_BASE:-https://raw.githubusercontent.com/${REPO}/${BRANCH}}"
RELEASE_API="https://api.github.com/repos/${REPO}/releases/latest"

INSTALL_DIR="${INSTALL_DIR:-${HOME}/subtitle-finder-deploy}"
SRC_DIR="${INSTALL_DIR}/src"
DATA_DIR="${DATA_DIR:-${INSTALL_DIR}/data}"
MEDIA_HOST_DIR="${MEDIA_HOST_DIR:-${INSTALL_DIR}/media}"
HTTP_PORT="${HTTP_PORT:-2280}"
TZ="${TZ:-Asia/Shanghai}"
ASSRT_TOKEN="${ASSRT_TOKEN:-}"
APP_UID="$(id -u)"
APP_GID="$(id -g)"

fail () {
    echo "ERROR: $*" >&2
    exit 1
}

require_command () {
    command -v "$1" >/dev/null 2>&1 || fail "$1 not found in PATH"
}

require_command curl
require_command tar
require_command docker

if docker compose version >/dev/null 2>&1; then
    COMPOSE=(docker compose)
elif command -v docker-compose >/dev/null 2>&1; then
    COMPOSE=(docker-compose)
else
    fail "Docker Compose not found (install docker compose plugin or docker-compose)"
fi

echo "[1/7] Preparing directories: $INSTALL_DIR"
mkdir -p "$INSTALL_DIR" "$DATA_DIR" "$MEDIA_HOST_DIR"
mkdir -p "$DATA_DIR/database" "$DATA_DIR/logs" "$DATA_DIR/run" "$DATA_DIR/downloaded"

echo "[2/7] Downloading installer and docker-compose.yml"
curl -fsSL "${RAW_BASE}/install-subtitle-finder.sh" -o "$INSTALL_DIR/install-subtitle-finder.sh"
curl -fsSL "${RAW_BASE}/docker/docker-compose.yml" -o "$INSTALL_DIR/docker-compose.yml"
chmod +x "$INSTALL_DIR/install-subtitle-finder.sh"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

APP_RELEASE_URL="${APP_RELEASE_URL:-}"
FRONTEND_RELEASE_URL="${FRONTEND_RELEASE_URL:-}"

extract_asset_url () {
    local asset_name="$1"
    awk -v target="$asset_name" '
        /"name":/ { current = index($0, "\"" target "\"") > 0 }
        /"browser_download_url":/ {
            if (current) {
                match($0, /"browser_download_url": *"[^"]*"/)
                if (RSTART) print substr($0, RSTART, RLENGTH)
                current = 0
            }
        }
    ' "$TMP_DIR/release.json" | sed 's/.*: *"//;s/"$//' | head -n 1
}

if [ -z "$APP_RELEASE_URL" ] || [ -z "$FRONTEND_RELEASE_URL" ]; then
    echo "[3/7] Finding release assets"
    curl -fsSL "$RELEASE_API" -o "$TMP_DIR/release.json"
    [ -z "$APP_RELEASE_URL" ] && APP_RELEASE_URL="$(extract_asset_url 'subtitle-finder.tar.gz')"
    [ -z "$FRONTEND_RELEASE_URL" ] && FRONTEND_RELEASE_URL="$(extract_asset_url 'subtitle-finder-frontend.tar.gz')"
fi
[ -n "$APP_RELEASE_URL" ] || fail "subtitle-finder.tar.gz not found in latest release; set APP_RELEASE_URL"
[ -n "$FRONTEND_RELEASE_URL" ] || fail "subtitle-finder-frontend.tar.gz not found in latest release; set FRONTEND_RELEASE_URL"

echo "[4/7] Downloading release artifacts"
curl -fsSL "$APP_RELEASE_URL" -o "$TMP_DIR/app.tar.gz"
curl -fsSL "$FRONTEND_RELEASE_URL" -o "$TMP_DIR/frontend.tar.gz"
mkdir -p "$TMP_DIR/app" "$TMP_DIR/frontend"
tar -xzf "$TMP_DIR/app.tar.gz" -C "$TMP_DIR/app"
tar -xzf "$TMP_DIR/frontend.tar.gz" -C "$TMP_DIR/frontend"

APP_ROOT="$(find "$TMP_DIR/app" -type f -path '*/bin/subtitle-finder.sh' -print -quit | sed 's#/bin/subtitle-finder.sh$##')"
FRONTEND_ROOT="$(find "$TMP_DIR/frontend" -type f -name index.html -print -quit | xargs dirname 2>/dev/null || true)"
[ -n "$APP_ROOT" ] || fail "app archive has no bin/subtitle-finder.sh"
[ -n "$FRONTEND_ROOT" ] || fail "frontend archive has no index.html"

echo "[5/7] Assembling Docker build context"
rm -rf "$SRC_DIR"
mkdir -p "$SRC_DIR/backend/src/main" "$SRC_DIR/backend/target/dist" "$SRC_DIR/subtitle-finder/dist" "$SRC_DIR/docker"
cp -R "$APP_ROOT/bin" "$SRC_DIR/backend/src/main/bin"
cp -R "$APP_ROOT/conf" "$SRC_DIR/backend/src/main/conf"
cp -R "$APP_ROOT/lib" "$SRC_DIR/backend/target/dist/lib"
cp -R "$FRONTEND_ROOT/." "$SRC_DIR/subtitle-finder/dist/"
for file in Dockerfile nginx.conf entrypoint.sh; do
    curl -fsSL "${RAW_BASE}/docker/${file}" -o "$SRC_DIR/docker/$file"
done
chmod +x "$SRC_DIR/docker/entrypoint.sh"

[ -f "$SRC_DIR/backend/src/main/bin/subtitle-finder.sh" ] || fail "assembled context missing subtitle-finder.sh"
[ -f "$SRC_DIR/backend/src/main/conf/subtitle-finder.conf" ] || fail "assembled context missing subtitle-finder.conf"
[ -f "$SRC_DIR/subtitle-finder/dist/index.html" ] || fail "assembled context missing dist/index.html"
if ! compgen -G "$SRC_DIR/backend/target/dist/lib/*.jar" >/dev/null; then
    fail "assembled context missing backend jars"
fi

echo "[6/7] Writing .env"
if [ -f "$INSTALL_DIR/.env" ]; then
    cp "$INSTALL_DIR/.env" "$INSTALL_DIR/.env.bak"
    echo "Existing .env backed up to $INSTALL_DIR/.env.bak"
fi
cat > "$INSTALL_DIR/.env" <<EOF
BUILD_CONTEXT=$SRC_DIR
BUILD_DOCKERFILE=docker/Dockerfile
UID=$APP_UID
GID=$APP_GID
APP_UID=$APP_UID
APP_GID=$APP_GID
HTTP_PORT=$HTTP_PORT
TZ=$TZ
MEDIA_ROOTS=/media
MEDIA_HOST_DIR="$MEDIA_HOST_DIR"
DATA_DIR="$DATA_DIR"
ASSRT_TOKEN="$ASSRT_TOKEN"
EOF

echo "[7/7] Building and starting Docker image"
cd "$INSTALL_DIR"
"${COMPOSE[@]}" -f docker-compose.yml up -d --build

echo "Done"
echo "URL: http://<this-host>:${HTTP_PORT}/subtitle-finder/"
if [ -z "$ASSRT_TOKEN" ]; then
    echo "NOTE: set the ASSRT token in Settings after login."
fi
