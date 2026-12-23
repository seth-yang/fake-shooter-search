# fake-shooter-search

[简体中文](README.zh_CN.md)

A self-hosted subtitle search and download tool. It watches media repositories on a schedule, searches ASSRT for matching subtitles, downloads the best match, and saves it next to the video file.

## Quick install (Docker only)

```bash
curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
```

The installer downloads `install-subtitle-finder.sh` and `docker/docker-compose.yml` into `$HOME/subtitle-finder`, then downloads the GitHub Release archive, builds the runtime image, and starts the container. No Node.js, Java, or nginx is needed on the host.

- `subtitle-finder.tar.gz` (or `subtitle-finder.zip` for Windows): `bin/`, `conf/`, `lib/`, `webapp/` (contents of `subtitle-finder/dist/`), `database/`, `downloaded/`, `logs/`, `run/`

Default URL: `http://<host>:2280/subtitle-finder/`

Common overrides: `APP_RELEASE_URL`, `INSTALL_DIR`, `MEDIA_HOST_DIR`, `HTTP_PORT`, `ASSRT_TOKEN`, `TZ`, `BRANCH`.

## Build release artifacts

From a development checkout with Node.js, Maven and JDK 21:

```bash
# Linux / macOS / Git Bash
./build-release.sh

# Windows
build-release.bat
```

This creates `./build/`, `./subtitle-finder.tar.gz` and `./subtitle-finder.zip` (both including `webapp/`). Upload them as assets on a GitHub Release.

## Features

- Web UI in Chinese with login, user management, theme switch, and dashboard
- Repository management for **Movie** and **TV** libraries
  - Movie: keeps one best-matching subtitle per video
  - TV: keeps all subtitle files found in a downloaded archive
- ASSRT subtitle search and detail lookup, with bearer-token authentication
- Filename cleanup and multiple search-keyword fallbacks for bilingual release names
- Subtitle format priority: `srt > ass > ssa > vtt > sub > idx > smi > sbv > ttml > sup`
- Language priority: Chinese + English, Chinese, Traditional Chinese + English, Traditional Chinese, English
- ZIP/RAR subtitle extraction, including GB18030 fallback for ZIP entry names
- Scheduled scans with Quartz-style six-field cron expressions
- Download history and failure reasons stored in SQLite
- Built-in directory browser for selecting repository paths (supports restricting visible roots)

## Architecture

| Layer | Technology |
| --- | --- |
| Backend | Java 21, Maven, embedded HTTP server, SQLite |
| Frontend | Vue 3, Vite, Naive UI |
| Subtitle source | ASSRT API |
| Runtime | Single Java process serving both the API and static frontend files |

## Requirements

- JDK 21 or newer
- Maven 3.9+ (or a compatible Maven version)
- Node.js with Vite 8 support (Node 20.19+ / 22.12+ recommended)
- An ASSRT API token

## Development

Build the backend:

```bash
cd backend
mvn clean package -DskipTests
```

You can run `org.dreamwork.tools.subtitles.finder.SubtitleDownloader` from an IDE with the Maven classpath. For normal runs, assemble a distribution with all dependencies under `lib/` and use the management scripts described below.

Start the frontend dev server in a second terminal:

```bash
cd subtitle-finder
npm install
npm run dev
```

Vite serves the UI at `http://localhost:5173` and proxies `/subtitle-finder/apis` to `http://127.0.0.1:2280` by default. Override the proxy target with `VITE_BACKEND_TARGET`, the API base path with `VITE_API_BASE` (default `/subtitle-finder/apis`), and the asset/router base with `VITE_PUBLIC_BASE` (default `/subtitle-finder/`). The asset/router base must match the backend context path `/subtitle-finder` (and the embedded httpd webapp root `webapp/`), while the API base must match `embedded.httpd.api-mapping` (`/apis` by default).

For a production build:

```bash
cd subtitle-finder
npm install
npm run build
```

Copy the contents of `subtitle-finder/dist/` into the deployment directory's `webapp/` folder.

## Deployment layout

The scripts and default configuration assume the application is laid out as follows:

```text
subtitle-finder/
├── bin/
│   ├── subtitle-finder.sh
│   └── subtitle-finder.bat
├── conf/
│   └── subtitle-finder.conf
├── lib/                 # application jar and all Maven dependencies
├── webapp/              # contents of subtitle-finder/dist/
├── database/            # SQLite database (persistent)
├── downloaded/          # fallback directory when a media directory is not writable
├── logs/
└── run/                 # PID file
```

The Maven project does not include an assembly/shade plugin. To assemble a distribution manually, copy the built project jar plus all dependency jars into `lib/`, and copy `backend/src/main/bin/` and `backend/src/main/conf/` next to it.

## Management scripts

From the `bin/` directory:

```bash
./subtitle-finder.sh start [args...]
./subtitle-finder.sh stop
./subtitle-finder.sh restart [args...]
./subtitle-finder.sh status
./subtitle-finder.sh run [args...]
```

On Windows, use `subtitle-finder.bat` with the same commands.

- `start` launches Java in the background and writes a PID file to `run/subtitle-finder.pid`
- `stop` calls the application with `--shutdown` for a graceful stop and waits up to `STOP_TIMEOUT` seconds (default 30); the scripts force loopback resolution for DSI's shutdown client and locate the actual `.shutdown-port` directory, because embedded-httpd may change `java.io.tmpdir` at startup
- `run` keeps Java in the foreground, which is suitable for containers
- Default JVM options are `-Xms128m -Xmx512m`
- `help` shows the script help; all other arguments (`--help`, `-h`, `-V`, DSI options, etc.) are forwarded to the DSI application

Useful environment variables:

| Variable | Meaning |
| --- | --- |
| `JAVA_HOME` / `JAVA` | Java executable to use |
| `JAVA_OPTS` | JVM options |
| `MAIN_CLASS` | Override the main class |
| `APP_CLASSPATH` | Override the classpath; defaults to `lib/*` |
| `LIB_DIR`, `LOG_DIR`, `RUN_DIR`, `PID_FILE` | Override runtime paths |
| `CONSOLE_LOG` | stdout log file; the batch script also supports `CONSOLE_ERR_LOG` |
| `STOP_TIMEOUT` | Graceful shutdown wait time in seconds |

## Web UI

Open:

```text
http://<host>:2280/subtitle-finder/    # native deployment (or HTTP_PORT set by install-application.sh)
http://<host>:2280/subtitle-finder/    # Docker Compose deployment (HTTP_PORT maps to container 2280)
```

The initial administrator account is:

```text
username: admin
password: admin123
```

Change this password immediately after the first login.

Main pages:

- **Home**: quick navigation
- **Repositories**: create/edit/delete repositories, browse media files, force subtitle downloads, and select directories with the built-in browser
- **Settings**: edit the scan cron expression and ASSRT token
- **Users**: create/edit users, change roles, enable/disable accounts, and change passwords (admin only)

The default scan schedule is `0 3 * * * ?` (every day at 03:00). Cron expressions use six Quartz-style fields, for example `0 0 7 * * ?` (07:00 daily) or `0 0/5 * * * ?` (every five minutes). Invalid cron values are rejected and the previous schedule is kept.

## ASSRT token

Without a token, subtitle search cannot work. Configure it in **Settings**, or provide it at startup:

- System property: `-Dassrt.token=TOKEN`
- Environment variable: `ASSRT_TOKEN=TOKEN`
- System setting stored in SQLite: `assrt.token`

Resolution order: database setting → system property → environment variable. The value in **Settings** takes effect immediately.

## Media paths and the directory browser

The application scans paths as seen from **its own filesystem**:

- Native install: paths refer to the host machine, so the directory browser can show Windows drive roots or `/` on Unix-like systems
- Docker: paths refer to the container filesystem, so host media directories must be mounted into the container first

The repository form has a **Browse...** button. In the directory dialog you can switch roots, enter subdirectories, go up, refresh, and select the current directory. A warning is shown when the selected directory is not writable.

To restrict which directories are visible, set a comma-separated list of roots:

```bash
# Linux/macOS
java -Dmedia.roots=/media,/data ...

# Windows
set MEDIA_ROOTS=D:\media,E:\shows
```

The equivalent environment variable is `MEDIA_ROOTS`. Paths outside the configured roots are rejected, including paths that attempt to escape through `..` or symbolic links. When no roots are configured, the OS filesystem roots are used.

## Docker notes

`docker/docker-compose.yml` builds an image from `docker/Dockerfile`. The image contains only the JRE and the extracted release archive: `subtitle-finder.tar.gz` goes to `/opt/subtitle-finder` (with the frontend in `/opt/subtitle-finder/webapp`). DSI 3.0.2's embedded httpd serves both the static frontend (including extensionless SPA routes) and the `/subtitle-finder/apis/` backend on container port 2280, so no nginx is required. Host `HTTP_PORT` maps to container port 2280; only persistent data and the media directory are bind-mounted. If you enable the `user` setting, the image files are chowned at build time using `APP_UID`/`APP_GID` (Compose passes `UID`/`GID`), but the host `DATA_DIR` directories still need to be writable by that UID/GID.

Run `./build-release.sh` first if you build manually; no Node.js, Java, or nginx is needed inside the Docker build itself.

Create `docker/.env` if you want to override defaults:

```dotenv
HTTP_PORT=2280
TZ=Asia/Shanghai
ASSRT_TOKEN=your-token
MEDIA_ROOTS=/media
MEDIA_HOST_DIR=D:\media
DATA_DIR=./data
```

Then start the service:

```bash
cd docker
docker compose up -d --build
docker compose logs -f subtitle-finder
```

Relative paths are resolved from the `docker/` directory. `database/`, `logs/`, `run/`, and `downloaded/` are persisted under `DATA_DIR` and are created automatically if missing. The `MEDIA_HOST_DIR` source must already exist. Use a single container instance: SQLite and local subtitle writes are not designed for multiple replicas sharing the same state.

## One-shot Docker image build

Both scripts build the frontend, backend, and Docker image from the **current checkout** by default, so cloning is skipped. If the script is not run inside a checkout, or if `CLONE_MODE=clone` is set, it clones into a temporary directory and cleans it up when finished.

Requirements: Node.js/npm, Java, Docker, and Maven (`mvn` on `PATH`, or set `MVN_CMD` / `MAVEN_HOME`). `git` is needed only in clone mode.

Linux/macOS/Git Bash:

```bash
chmod +x docker/build-docker.sh  # first run only
docker/build-docker.sh
```

Windows Command Prompt:

```bat
docker\build-docker.bat
```

Useful overrides (shell / batch):

```bash
export CLONE_MODE=local          # auto (default) | local | clone
export REPO_DIR=/path/to/checkout
export IMAGE=subtitle-finder:latest
export MVN_CMD=/opt/maven/bin/mvn
docker/build-docker.sh
```

```bat
set CLONE_MODE=clone
set REPO_URL=https://github.com/seth-yang/fake-shooter-search.git
set BRANCH=main
set MVN_CMD=D:\apache\apache-maven-3.9.5\bin\mvn.cmd
docker\build-docker.bat
```

`CLONE_MODE=auto` detects a Git checkout and uses it; otherwise it clones. `KEEP_WORKDIR=1` keeps the temporary clone for inspection in clone mode. The scripts build the image only; they do not start the container.

## HTTP API

- Web UI session endpoints: `/user/login`, `/user/logout`, `/user/current`, etc.
- External API endpoints: `/api/user/*`; clients pass the server-issued session id in the `X-Managed-Session` header
- Management endpoints: `/manage/*`; configuration and directory-browsing endpoints require a Web UI session

All endpoints are served under the `/subtitle-finder` context path by default.

## Security notes

- Change the default `admin/admin123` password before exposing the service.
- Repository and download endpoints currently do not perform explicit login checks. Keep the service on a trusted network or place it behind an authenticating reverse proxy.
- Subtitle download requires write permission on the video's directory; the application falls back to `../downloaded` when that directory is read-only.
- ASSRT quota errors and API failures are recorded in the SQLite download log.

## License

MIT. See [LICENSE](LICENSE).
