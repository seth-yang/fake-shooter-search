#!/usr/bin/env bash
# One-shot build: build backend and frontend, then build Docker image.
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

require_command npm
require_command docker

if [ "$CLONE_MODE" = clone ]; then
    require_command git
fi

if [ -n "${JAVA_HOME:-}" ]; then
    [ -x "$JAVA_HOME/bin/java" ] || fail "JAVA_HOME does not point to a JDK/JRE: $JAVA_HOME"
else
    require_command java
fi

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

    echo "[1/5] Cloning $REPO_URL ($BRANCH)"
    git clone --depth 1 --branch "$BRANCH" "$REPO_URL" "$SRC_DIR"
else
    echo "[1/5] Using local repository $SRC_DIR (clone skipped)"
fi

[ -f "$SRC_DIR/docker/Dockerfile" ] || fail "not a subtitle-finder checkout: $SRC_DIR"
[ -f "$SRC_DIR/backend/pom.xml" ] || fail "backend/pom.xml not found in $SRC_DIR"
[ -f "$SRC_DIR/subtitle-finder/package.json" ] || fail "subtitle-finder/package.json not found in $SRC_DIR"

echo "[2/5] Building frontend"
(
    cd "$SRC_DIR/subtitle-finder"
    npm ci || npm install
    npm run build
)
[ -f "$SRC_DIR/subtitle-finder/dist/index.html" ] || fail "frontend build did not produce dist/index.html"

echo "[3/5] Building backend"
POM="$SRC_DIR/backend/pom.xml"
LIB_DIR="$SRC_DIR/backend/target/dist/lib"
"$MVN_CMD" -f "$POM" -DskipTests clean package
"$MVN_CMD" -f "$POM" "-DoutputDirectory=$LIB_DIR" dependency:copy-dependencies
find "$SRC_DIR/backend/target" -maxdepth 1 -type f -name '*.jar' -exec cp -f {} "$LIB_DIR/" \;
if ! compgen -G "$LIB_DIR/*.jar" >/dev/null; then
    fail "no jar files in $LIB_DIR"
fi

echo "[4/5] Building Docker image $IMAGE"
docker build --file "$SRC_DIR/docker/Dockerfile" --tag "$IMAGE" "$SRC_DIR"

echo "[5/5] Done: $IMAGE"
