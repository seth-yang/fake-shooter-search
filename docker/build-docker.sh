#!/usr/bin/env bash
# One-shot build: build release tarballs, then build the Docker image.
# By default the current checkout is used; set CLONE_MODE=clone to clone into a temporary directory.
# Override with environment variables:
#   CLONE_MODE=auto|local|clone, REPO_DIR, REPO_URL, BRANCH, IMAGE,
#   MVN_CMD, MAVEN_HOME, JAVA_HOME, KEEP_WORKDIR

set -euo pipefail

fail () {
    echo "ERROR: $*" >&2
    exit 1
}

require_command () {
    command -v "$1" >/dev/null 2>&1 || fail "$1 not found in PATH"
}

REPO_URL="${REPO_URL:-https://github.com/seth-yang/fake-shooter-search.git}"
BRANCH="${BRANCH:-main}"
IMAGE="${IMAGE:-subtitle-finder:latest}"
CLONE_MODE="${CLONE_MODE:-auto}"
KEEP_WORKDIR="${KEEP_WORKDIR:-0}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="${REPO_DIR:-$(cd "$SCRIPT_DIR/.." && pwd)}"

if [ "$CLONE_MODE" = auto ]; then
    if git -C "$REPO_DIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
        CLONE_MODE=local
    else
        CLONE_MODE=clone
    fi
fi

case "$CLONE_MODE" in
    local|skip|none)
        CLONE_MODE=local
        ;;
    clone|fresh|force)
        CLONE_MODE=clone
        ;;
    *)
        fail "invalid CLONE_MODE: $CLONE_MODE (expected auto, local or clone)"
        ;;
esac

require_command docker
if [ "$CLONE_MODE" = clone ]; then
    require_command git
fi

WORK_DIR=""
SRC_DIR="$REPO_DIR"

if [ "$CLONE_MODE" = clone ]; then
    WORK_DIR="$(mktemp -d "${TMPDIR:-/tmp}/subtitle-finder-build.XXXXXX")"
    SRC_DIR="$WORK_DIR/src"
    cleanup () {
        case "$KEEP_WORKDIR" in
            1|true|TRUE|yes|YES)
                echo "Work directory kept: $WORK_DIR"
                ;;
            *)
                rm -rf "$WORK_DIR"
                ;;
        esac
    }
    trap cleanup EXIT

    echo "[1/4] Cloning $REPO_URL ($BRANCH)"
    git clone --depth 1 --branch "$BRANCH" "$REPO_URL" "$SRC_DIR"
else
    echo "[1/4] Using local repository $SRC_DIR (clone skipped)"
fi

[ -f "$SRC_DIR/docker/Dockerfile" ] || fail "not a subtitle-finder checkout: $SRC_DIR"
[ -f "$SRC_DIR/build-release.sh" ] || fail "build-release.sh not found in $SRC_DIR"

echo "[2/4] Building release artifacts"
bash "$SRC_DIR/build-release.sh"
[ -f "$SRC_DIR/subtitle-finder.tar.gz" ] || fail "subtitle-finder.tar.gz was not generated"
[ -f "$SRC_DIR/subtitle-finder-frontend.tar.gz" ] || fail "subtitle-finder-frontend.tar.gz was not generated"

echo "[3/4] Building Docker image $IMAGE"
docker build --file "$SRC_DIR/docker/Dockerfile" --tag "$IMAGE" "$SRC_DIR"

echo "[4/4] Done: $IMAGE"
