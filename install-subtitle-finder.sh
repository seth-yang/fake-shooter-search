#!/usr/bin/env bash
# One-line installer for subtitle-finder.
#   curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
#
# Downloads the GitHub Release archive subtitle-finder.tar.gz (app layout including
# webapp/), then downloads docker-compose.yml and the Dockerfile, builds the runtime
# image and starts it.
set -euo pipefail

REPO="seth-yang/fake-shooter-search"
BRANCH="${BRANCH:-main}"
RAW_BASE="${RAW_BASE:-https://raw.githubusercontent.com/${REPO}/${BRANCH}}"
RELEASE_API="https://api.github.com/repos/${REPO}/releases/latest"

INSTALL_DIR="${INSTALL_DIR:-${HOME}/subtitle-finder}"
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

if [ -z "$APP_RELEASE_URL" ]; then
    echo "[3/7] Finding release assets"
    curl -fsSL "$RELEASE_API" -o "$TMP_DIR/release.json"
    APP_RELEASE_URL="$(extract_asset_url 'subtitle-finder.tar.gz')"
fi
[ -n "$APP_RELEASE_URL" ] || fail "subtitle-finder.tar.gz not found in latest release; set APP_RELEASE_URL"

echo "[4/7] Downloading release artifact"
curl -fsSL "$APP_RELEASE_URL" -o "$TMP_DIR/subtitle-finder.tar.gz"
tar -tzf "$TMP_DIR/subtitle-finder.tar.gz" > "$TMP_DIR/app.list"
grep -qE '(^|/)bin/subtitle-finder\.sh$' "$TMP_DIR/app.list" || fail "app archive has no bin/subtitle-finder.sh"
grep -qE '(^|/)conf/subtitle-finder\.conf$' "$TMP_DIR/app.list" || fail "app archive has no conf/subtitle-finder.conf"
grep -qE '(^|/)lib/[^/]+\.jar$' "$TMP_DIR/app.list" || fail "app archive has no lib/*.jar"
grep -qE '(^|/)webapp/index\.html$' "$TMP_DIR/app.list" || fail "app archive has no webapp/index.html"

echo "[5/7] Assembling Docker build context"
rm -rf "$SRC_DIR"
mkdir -p "$SRC_DIR/docker"
cp "$TMP_DIR/subtitle-finder.tar.gz" "$SRC_DIR/subtitle-finder.tar.gz"
curl -fsSL "${RAW_BASE}/docker/Dockerfile" -o "$SRC_DIR/docker/Dockerfile"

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
