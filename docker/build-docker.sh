#!/usr/bin/env bash
# One-shot build: clone from GitHub, build backend and frontend, build Docker image.
# Override with environment variables:
#   REPO_URL, BRANCH, IMAGE, MVN_CMD, MAVEN_HOME, JAVA_HOME, KEEP_WORKDIR

set -euo pipefail

REPO_URL="${REPO_URL:-https://github.com/seth-yang/fake-shooter-search.git}"
BRANCH="${BRANCH:-main}"
IMAGE="${IMAGE:-subtitle-finder:latest}"
KEEP_WORKDIR="${KEEP_WORKDIR:-0}"

fail () {
    echo "ERROR: $*" >&2
    exit 1
}

require_command () {
    command -v "$1" >/dev/null 2>&1 || fail "$1 not found in PATH"
}

require_command git
require_command npm
require_command docker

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
[ -f "$SRC_DIR/docker/Dockerfile" ] || fail "cloned repository has no docker/Dockerfile"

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
