#!/usr/bin/env bash
# One-line installer for subtitle-finder.
#   curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
#
# Downloads the GitHub Release archive subtitle-finder.tar.gz (app layout including
# webapp/), installs Docker on Debian/Ubuntu (apt), Fedora/RHEL (dnf/yum), Arch
# (pacman) and openSUSE (zypper) if missing, then downloads docker-compose.yml and
# the Dockerfile, builds the runtime image and starts it.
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

run_root () {
    if [ "$(id -u)" -eq 0 ]; then
        "$@"
    elif command -v sudo >/dev/null 2>&1; then
        sudo "$@"
    else
        fail "sudo is required to install packages"
    fi
}

detect_pkg_manager () {
    if command -v apt-get >/dev/null 2>&1; then
        printf 'apt'
    elif command -v dnf >/dev/null 2>&1; then
        printf 'dnf'
    elif command -v yum >/dev/null 2>&1; then
        printf 'yum'
    elif command -v pacman >/dev/null 2>&1; then
        printf 'pacman'
    elif command -v zypper >/dev/null 2>&1; then
        printf 'zypper'
    else
        fail "no supported package manager found (apt-get, dnf, yum, pacman, zypper); install Docker, curl and tar manually"
    fi
}

ensure_base_packages () {
    local missing=()
    command -v curl >/dev/null 2>&1 || missing+=(curl)
    command -v tar >/dev/null 2>&1 || missing+=(tar)
    [ ${#missing[@]} -eq 0 ] && return 0

    echo "[0/7] Installing base packages (${missing[*]})"
    case "$PKG_MANAGER" in
        apt)
            run_root apt-get update
            run_root apt-get install -y "${missing[@]}"
            ;;
        dnf|yum)
            run_root "$PKG_MANAGER" install -y "${missing[@]}"
            ;;
        pacman)
            run_root pacman -Syu --noconfirm --needed "${missing[@]}"
            ;;
        zypper)
            run_root zypper --non-interactive install "${missing[@]}"
            ;;
    esac
}

install_docker () {
    echo "[0/7] Installing Docker ($PKG_MANAGER)"
    case "$PKG_MANAGER" in
        apt)
            run_root apt-get update
            run_root apt-get install -y docker.io
            if apt-cache show docker-compose-v2 >/dev/null 2>&1; then
                run_root apt-get install -y docker-compose-v2
            else
                run_root apt-get install -y docker-compose || true
            fi
            ;;
        dnf|yum)
            local os_id=""
            if [ -r /etc/os-release ]; then
                # shellcheck disable=SC1091
                . /etc/os-release
                os_id="${ID:-}"
            fi
            local repo_url="https://download.docker.com/linux/centos/docker-ce.repo"
            case "$os_id" in
                fedora) repo_url="https://download.docker.com/linux/fedora/docker-ce.repo" ;;
            esac
            if [ "$PKG_MANAGER" = dnf ]; then
                run_root dnf install -y dnf-plugins-core
                run_root dnf config-manager --add-repo "$repo_url"
            else
                run_root yum install -y yum-utils
                run_root yum-config-manager --add-repo "$repo_url"
            fi
            run_root "$PKG_MANAGER" install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
            ;;
        pacman)
            run_root pacman -Syu --noconfirm --needed docker docker-compose
            ;;
        zypper)
            run_root zypper --non-interactive install docker docker-compose
            ;;
    esac

    if command -v systemctl >/dev/null 2>&1; then
        run_root systemctl enable --now docker 2>/dev/null || true
    fi
    if [ "$(id -u)" -ne 0 ] && command -v usermod >/dev/null 2>&1; then
        run_root usermod -aG docker "$(id -un)" 2>/dev/null || true
        echo "NOTE: $(id -un) was added to the docker group; run 'newgrp docker' or log in again to use docker without sudo."
    fi
}

PKG_MANAGER="$(detect_pkg_manager)"
ensure_base_packages
require_command curl
require_command tar

if ! command -v docker >/dev/null 2>&1; then
    install_docker
fi
require_command docker

DOCKER_BIN=docker
if ! docker info >/dev/null 2>&1 && [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1; then
    DOCKER_BIN="sudo docker"
fi

if $DOCKER_BIN compose version >/dev/null 2>&1; then
    COMPOSE=($DOCKER_BIN compose)
elif command -v docker-compose >/dev/null 2>&1; then
    if [ "$DOCKER_BIN" != "docker" ]; then
        COMPOSE=(sudo docker-compose)
    else
        COMPOSE=(docker-compose)
    fi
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
