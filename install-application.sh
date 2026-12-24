#!/usr/bin/env bash
# Bare-metal installer for subtitle-finder on Debian/Ubuntu (apt),
# Fedora/RHEL (dnf/yum), Arch (pacman) and openSUSE (zypper) systems.
# Installs JRE 21, places the prebuilt app in $INSTALL_DIR (frontend in
# $INSTALL_DIR/webapp, served by the embedded httpd), then starts the app.
set -euo pipefail

REPO="${REPO:-seth-yang/fake-shooter-search}"
RELEASE_API="https://api.github.com/repos/${REPO}/releases/latest"
VERSION="${VERSION:-}"
INSTALL_DIR="${INSTALL_DIR:-${HOME}/subtitle-finder}"
HTTP_PORT="${HTTP_PORT:-2280}"
JAVA_PACKAGE="${JAVA_PACKAGE:-}"
APP_RELEASE_URL="${APP_RELEASE_URL:-}"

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
        fail "no supported package manager found (apt-get, dnf, yum, pacman, zypper); install Java 21 and curl manually"
    fi
}

PKG_MANAGER="$(detect_pkg_manager)"

install_packages () {
    local java_pkg="${JAVA_PACKAGE:-}"
    if [ -z "$java_pkg" ]; then
        case "$PKG_MANAGER" in
            apt)    java_pkg="openjdk-21-jre-headless" ;;
            dnf|yum|zypper) java_pkg="java-21-openjdk-headless" ;;
            pacman) java_pkg="jdk21-openjdk" ;;
        esac
    fi
    case "$PKG_MANAGER" in
        apt)
            run_root apt-get update
            run_root apt-get install -y "$java_pkg" curl
            ;;
        dnf|yum)
            run_root "$PKG_MANAGER" install -y "$java_pkg" curl
            ;;
        pacman)
            run_root pacman -Syu --noconfirm --needed "$java_pkg" curl
            ;;
        zypper)
            run_root zypper --non-interactive install "$java_pkg" curl
            ;;
    esac
}

case "$HTTP_PORT" in
    ''|*[!0-9]*)
        fail "invalid HTTP_PORT: $HTTP_PORT"
        ;;
esac
[ "$HTTP_PORT" -ge 1 ] && [ "$HTTP_PORT" -le 65535 ] || fail "invalid HTTP_PORT: $HTTP_PORT"

echo "[1/5] Installing packages ($PKG_MANAGER)"
install_packages

require_command curl
require_command tar

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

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

if [ -n "$VERSION" ]; then
    APP_RELEASE_URL="${APP_RELEASE_URL:-https://github.com/${REPO}/releases/download/${VERSION}/subtitle-finder.tar.gz}"
fi

if [ -z "$APP_RELEASE_URL" ]; then
    echo "[2/5] Finding release assets"
    curl -fsSL "$RELEASE_API" -o "$TMP_DIR/release.json"
    APP_RELEASE_URL="$(extract_asset_url 'subtitle-finder.tar.gz')"
fi
[ -n "$APP_RELEASE_URL" ] || fail "subtitle-finder.tar.gz not found in latest release; set VERSION or APP_RELEASE_URL"

echo "[3/5] Downloading release artifact"
curl -fsSL "$APP_RELEASE_URL" -o "$TMP_DIR/subtitle-finder.tar.gz"

tar -tzf "$TMP_DIR/subtitle-finder.tar.gz" > "$TMP_DIR/app.list"
grep -qE '(^|/)bin/subtitle-finder\.sh$' "$TMP_DIR/app.list" || fail "app archive has no bin/subtitle-finder.sh"
grep -qE '(^|/)conf/subtitle-finder\.conf$' "$TMP_DIR/app.list" || fail "app archive has no conf/subtitle-finder.conf"
grep -qE '(^|/)lib/[^/]+\.jar$' "$TMP_DIR/app.list" || fail "app archive has no lib/*.jar"
grep -qE '(^|/)webapp/index\.html$' "$TMP_DIR/app.list" || fail "app archive has no webapp/index.html"

echo "[4/5] Installing application to $INSTALL_DIR"
mkdir -p "$INSTALL_DIR"
tar -xzf "$TMP_DIR/subtitle-finder.tar.gz" -C "$INSTALL_DIR"
chmod +x "$INSTALL_DIR/bin/subtitle-finder.sh"

# embedded-httpd listens on 2280 by default; honor HTTP_PORT if overridden.
if [ "$HTTP_PORT" != "2280" ]; then
    CONF_FILE="$INSTALL_DIR/conf/subtitle-finder.conf"
    if grep -qE '^[[:space:]]*embedded\.httpd\.port[[:space:]]*=' "$CONF_FILE"; then
        sed -i -E "s/^([[:space:]]*embedded\.httpd\.port[[:space:]]*=).*/\1 $HTTP_PORT/" "$CONF_FILE"
    else
        printf '\nembedded.httpd.port = %s\n' "$HTTP_PORT" >> "$CONF_FILE"
    fi
fi

echo "[5/5] Starting application"
"$INSTALL_DIR/bin/subtitle-finder.sh" restart

# Collect the host's IPv4 addresses (embedded-httpd binds 0.0.0.0).
host_ips () {
    local raw="" addr seen=" "
    local -a ips=()

    if command -v hostname >/dev/null 2>&1; then
        raw="$(hostname -I 2>/dev/null || true)"
    fi
    if [ -z "$raw" ] && command -v ip >/dev/null 2>&1; then
        raw="$(ip -4 -o addr show scope global 2>/dev/null | awk '{print $4}' | cut -d/ -f1 | tr '\n' ' ')"
    fi
    if [ -z "$raw" ] && command -v ifconfig >/dev/null 2>&1; then
        raw="$(ifconfig 2>/dev/null | awk '/inet / {print $2}' | sed 's/addr://' | tr '\n' ' ')"
    fi

    for addr in $raw; do
        case "$addr" in
            127.*|*:*|'') continue ;;
            *.*.*.*) ;;
            *) continue ;;
        esac
        case "$seen" in
            *" $addr "*) ;;
            *) seen="$seen$addr "; ips+=("$addr") ;;
        esac
    done
    ips+=("127.0.0.1")

    printf '%s\n' "${ips[@]}"
}

echo "Done"
echo "URLs:"
while IFS= read -r addr; do
    if [ -n "$addr" ]; then
        echo "  http://${addr}:${HTTP_PORT}/subtitle-finder/"
    fi
done < <(host_ips)
