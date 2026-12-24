# fake-shooter-search

[简体中文](README.md)

A self-hosted subtitle search and download tool. It watches media repositories on a schedule, searches ASSRT for matching subtitles, picks the best match, and saves it next to the video file. The embedded httpd in DSI 3.0.2 serves both the static frontend and the backend API, so no separate web server is required.

## Features

- Chinese Web UI with login, user management, theme switch, and dashboard
- Two repository types: **Movie** (keeps one best-matching subtitle per video) and **TV** (keeps all subtitle files found in a downloaded archive)
- ASSRT search and detail lookup with bearer-token authentication; filename cleanup and multiple search-keyword fallbacks
- Subtitle format priority: `srt > ass > ssa > vtt > sub > idx > smi > sbv > ttml > sup`
- Language priority: Chinese + English, Chinese, Traditional Chinese + English, Traditional Chinese, English
- ZIP/RAR extraction (ZIP entry names try UTF-8 and GB18030)
- Scheduled scans with Quartz-style six-field cron expressions; SQLite stores download history and failure reasons
- Built-in directory browser for selecting repository paths, with configurable visible roots

## 1. One-line install (bare metal)

> [!WARNING]
> **This installer modifies system packages: it installs the Java 21 runtime and `curl` via the system package manager, and requires `sudo` / root privileges.**
> It detects Debian/Ubuntu (apt), Fedora/RHEL (dnf/yum), Arch (pacman), and openSUSE (zypper) automatically; the JRE package is `openjdk-21-jre-headless` (apt), `java-21-openjdk-headless` (dnf/yum/zypper), or `jdk21-openjdk` (pacman). Make sure you accept installing these packages before running the command below.

```bash
curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-application.sh | bash
```

The script installs the Java 21 JRE and curl, fetches the latest `subtitle-finder.tar.gz` from GitHub Release, extracts it into `$INSTALL_DIR` (default `$HOME/subtitle-finder`), updates `conf/subtitle-finder.conf` if `HTTP_PORT` is overridden, starts the app, and prints access URLs by enumerating the host's IPv4 addresses.

Environment overrides (prefix the command, e.g. `HTTP_PORT=3000 curl ... | bash`):

| Variable | Default | Description |
| --- | --- | --- |
| `INSTALL_DIR` | `$HOME/subtitle-finder` | Installation directory |
| `HTTP_PORT` | `2280` | HTTP port, written into `conf/subtitle-finder.conf` |
| `VERSION` | empty (latest) | Release version, e.g. `v1.0.0` |
| `APP_RELEASE_URL` | auto-resolved | Direct URL to `subtitle-finder.tar.gz` |
| `JAVA_PACKAGE` | auto-selected by distro | Override the JRE package name (apt: `openjdk-21-jre-headless`; dnf/yum/zypper: `java-21-openjdk-headless`; pacman: `jdk21-openjdk`) |

### Start / stop the application

Use the management script under `bin/` (on Windows use `subtitle-finder.bat`, same commands):

```bash
cd ~/subtitle-finder/bin
./subtitle-finder.sh start          # start in background, PID written to run/subtitle-finder.pid
./subtitle-finder.sh stop           # graceful stop (--shutdown)
./subtitle-finder.sh restart        # restart
./subtitle-finder.sh status         # show running status
./subtitle-finder.sh run            # run in foreground
./subtitle-finder.sh help           # show script help
```

`start` / `restart` forward any extra arguments to the application, e.g. `./subtitle-finder.sh start -Dassrt.token=TOKEN`. Default JVM options are `-Xms128m -Xmx512m` (override with `JAVA_OPTS`); `STOP_TIMEOUT` sets the graceful shutdown wait in seconds (default 30).

Open the URL printed by the installer, or visit `http://<host>:2280/subtitle-finder/`.

## 2. Manual installation

> [!NOTE]
> Manual installation **does not** install Java for you. **Provide your own Java 21 Runtime (JRE 21 or JDK 21)**, otherwise the application will not start. For example on Debian/Ubuntu:
> ```bash
> sudo apt -y install openjdk-21-jre-headless
> ```
> On Windows, install JDK 21 (e.g. from Adoptium) and make sure `java` is on `PATH` or set `JAVA_HOME`.

Download `subtitle-finder.tar.gz` (Linux/macOS) or `subtitle-finder.zip` (Windows) from GitHub Releases. Both have identical contents and already include the frontend in `webapp/`:

```bash
# Linux / macOS
mkdir -p "$HOME/subtitle-finder"
tar -xzf subtitle-finder.tar.gz -C "$HOME/subtitle-finder"
cd "$HOME/subtitle-finder/bin"
./subtitle-finder.sh start
```

On Windows, extract `subtitle-finder.zip` with File Explorer, open the `bin` folder, and run:

```bat
subtitle-finder.bat start
```

Extracted layout:

```text
subtitle-finder/
├── bin/
│   ├── subtitle-finder.sh         # Linux / macOS / Git Bash management script
│   └── subtitle-finder.bat        # Windows management script
├── conf/
│   └── subtitle-finder.conf       # main configuration file
├── lib/                           # application jar and all Maven dependencies
├── webapp/                        # frontend static resources (included in the archive)
├── database/                      # SQLite database (persistent)
├── downloaded/                    # fallback directory when a media directory is not writable
├── logs/
└── run/                           # PID file
```

Start/stop commands are the same as in [1. Start / stop the application](#start--stop-the-application). Open `http://<host>:2280/subtitle-finder/`.

## 3. One-line install (Docker)

> [!NOTE]
> The script auto-detects the package manager (apt / dnf / yum / pacman / zypper). If **Docker is not installed**, it installs Docker and Docker Compose and enables the service (requires `sudo` / root); otherwise it uses the existing installation. You can also install it yourself beforehand, e.g. on Debian/Ubuntu:
> ```bash
> sudo apt -y install docker.io docker-compose-v2
> sudo usermod -aG docker "$USER"   # takes effect after re-login
> ```

```bash
curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
```

The script downloads `install-subtitle-finder.sh` and `docker/docker-compose.yml` into `$INSTALL_DIR` (default `$HOME/subtitle-finder`), fetches `subtitle-finder.tar.gz` from GitHub Release, assembles the Docker build context, writes `.env`, builds the image, and starts the container. The image contains only the JRE and the extracted app (frontend at `/opt/subtitle-finder/webapp`); the DSI 3.0.2 embedded httpd serves both static resources and `/subtitle-finder/apis/` on container port 2280, with host `HTTP_PORT` mapped to container port 2280.

Environment overrides:

| Variable | Default | Description |
| --- | --- | --- |
| `INSTALL_DIR` | `$HOME/subtitle-finder` | Installation directory (`.env`, `docker-compose.yml`, `data/`, `media/`) |
| `HTTP_PORT` | `2280` | Host port mapped to the container |
| `DATA_DIR` | `$INSTALL_DIR/data` | Persistent data directory (database/logs/run/downloaded) |
| `MEDIA_HOST_DIR` | `$INSTALL_DIR/media` | Host media directory (must exist; mounted at `/media` in the container) |
| `ASSRT_TOKEN` | empty | ASSRT token; can also be set in Settings after login |
| `TZ` | `Asia/Shanghai` | Time zone |
| `BRANCH` | `main` | Branch used to fetch the installer and compose file |
| `APP_RELEASE_URL` | auto-resolved | Direct URL to `subtitle-finder.tar.gz` |

### Container start / stop

```bash
cd ~/subtitle-finder
docker compose up -d                     # start
docker compose down                      # stop and remove the container
docker compose logs -f subtitle-finder   # follow logs
docker compose up -d --build             # rebuild image and restart after editing .env
```

Use a single container instance: SQLite and local subtitle writes are not designed for multiple replicas sharing the same state.

## 4. Configuration and examples

Regardless of the installation method, configuration centers on the following places.

### 4.1 Main config file `conf/subtitle-finder.conf`

Shipped in the release archive and read by DSI at startup (override the path with `-c /path/to/conf`). Common keys:

```properties
# embedded httpd (serves both the frontend and the API)
embedded.httpd.host            = 0.0.0.0
embedded.httpd.port            = 2280
embedded.httpd.context-path    = /subtitle-finder
embedded.httpd.base            = ../webapp
embedded.httpd.api-mapping     = /apis

embedded.httpd.websocket.enabled = off
dsi.embedded.httpd.managed.session.enabled = on
dsi.embedded.httpd.session.timeout         = 1800000
```

- Change `embedded.httpd.port` to change the listening port (the bare-metal installer's `HTTP_PORT` rewrites this line).
- `embedded.httpd.base` defaults to `../webapp` (relative to `bin/`); `context-path` must match the frontend asset prefix.

### 4.2 Application parameters (system properties / environment / DB settings)

| Parameter | System property | Environment variable | Description |
| --- | --- | --- | --- |
| ASSRT token | `-Dassrt.token=TOKEN` | `ASSRT_TOKEN` | Required for subtitle search; can also be set in Web UI **Settings** |
| Media roots | `-Dmedia.roots=/media,/data` | `MEDIA_ROOTS` | Comma-separated list restricting the directory browser's visible roots; defaults to OS filesystem roots |
| Scan schedule | Web UI **Settings** `scanner.task.cron` | — | Quartz-style 6-field cron, default `0 3 * * * ?` (03:00 daily) |

Token resolution order: **database setting → system property → environment variable** (changes in **Settings** take effect immediately). When `MEDIA_ROOTS` is set, any path outside the configured roots (including `..` or symlink escapes) is rejected.

Example (bare metal, injected at startup):

```bash
cd ~/subtitle-finder/bin
JAVA_OPTS="-Xms128m -Xmx512m -Dassrt.token=YOUR_TOKEN -Dmedia.roots=/media,/data" \
  ./subtitle-finder.sh restart
```

### 4.3 Management script environment variables

| Variable | Description |
| --- | --- |
| `JAVA_HOME` / `JAVA` | Java executable to use |
| `JAVA_OPTS` | JVM options (default `-Xms128m -Xmx512m`) |
| `MAIN_CLASS` | Override the main class |
| `APP_CLASSPATH` | Override the classpath (default `lib/*`) |
| `LIB_DIR`, `LOG_DIR`, `RUN_DIR`, `PID_FILE` | Override runtime paths |
| `CONSOLE_LOG` | stdout log file (`.bat` also supports `CONSOLE_ERR_LOG`) |
| `STOP_TIMEOUT` | Graceful shutdown wait time in seconds (default 30) |

### 4.4 Docker `.env` example

The one-line Docker installer generates `$INSTALL_DIR/.env`. For manual Compose use, override defaults in `docker/.env` (relative paths resolve from the `docker/` directory):

```dotenv
HTTP_PORT=2280
TZ=Asia/Shanghai
ASSRT_TOKEN=your-token
JAVA_OPTS=-Xms128m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8
MEDIA_ROOTS=/media
MEDIA_HOST_DIR=/path/on/host/to/media
DATA_DIR=./data
```

`database/`, `logs/`, `run/`, and `downloaded/` persist under `DATA_DIR` (created automatically if missing). The `MEDIA_HOST_DIR` source must already exist and is visible inside the container at `/media`.

### 4.5 Access and default account

```text
http://<host>:2280/subtitle-finder/
username: admin
password: admin123
```

**Change the default password immediately after the first login.** Main pages: Home, Repositories (create/edit/delete, force downloads, directory browser), Settings (cron and ASSRT token), Users (admin only).

## 5. Development setup and workflow

### Requirements

- JDK 21 or newer
- Maven 3.9+
- Node.js with Vite 8 support (Node 20.19+ / 22.12+ recommended)
- An ASSRT API token

### Backend

```bash
cd backend
mvn clean package -DskipTests
```

You can run the main class `org.dreamwork.tools.subtitles.finder.SubtitleDownloader` directly from an IDE with the Maven classpath.

### Frontend dev server

In a second terminal:

```bash
cd subtitle-finder
npm install
npm run dev
```

Vite serves the UI at `http://localhost:5173` and proxies `/subtitle-finder/apis` to `http://127.0.0.1:2280` by default. Override with the following environment variables:

| Variable | Default | Description |
| --- | --- | --- |
| `VITE_BACKEND_TARGET` | `http://127.0.0.1:2280` | Proxy target (backend address) |
| `VITE_API_BASE` | `/subtitle-finder/apis` | API base path; must match `embedded.httpd.api-mapping` |
| `VITE_PUBLIC_BASE` | `/subtitle-finder` | Asset/router base; must match `embedded.httpd.context-path` |

Production build:

```bash
cd subtitle-finder
npm install
npm run build
```

Copy the contents of `subtitle-finder/dist/` into the deployment directory's `webapp/` folder.

### Build release artifacts

On a development machine with Node.js, Maven, and JDK 21:

```bash
# Linux / macOS / Git Bash
./build-release.sh

# Windows
build-release.bat
```

This builds the frontend and backend, assembles `build/app/` (including `webapp/`), and produces two identical release archives: `subtitle-finder.tar.gz` and `subtitle-finder.zip`. Upload them as assets on a GitHub Release (installers use `.tar.gz`; `.zip` is for manual extraction on Windows).

### One-shot Docker image build

`docker/build-docker.sh` / `docker/build-docker.bat` builds the frontend, backend, and Docker image from the current checkout (or a clone). It builds the image only and does not start the container. Requires Node.js, Java, Maven, and Docker on the host (`git` is needed only in clone mode):

```bash
docker/build-docker.sh          # Linux / macOS / Git Bash
```
```bat
docker\build-docker.bat         # Windows
```

Useful overrides: `CLONE_MODE=auto|local|clone`, `REPO_DIR`, `IMAGE=subtitle-finder:latest`, `MVN_CMD` / `MAVEN_HOME`, `KEEP_WORKDIR=1`.

### Typical workflow

1. Configure an ASSRT token (IDE run parameters, environment variable, or **Settings**).
2. Start the backend (run the main class in the IDE, or assemble a distribution and run `bin/subtitle-finder.sh start`).
3. Start the frontend with `npm run dev`, debug at `http://localhost:5173`; the API is proxied to the backend by Vite.
4. After frontend changes, run `npm run build` and sync to `webapp/`, or re-run `build-release.sh` for a full archive.
5. Restart the service with `subtitle-finder.sh restart` to verify.

## HTTP API

All endpoints are served under the `/subtitle-finder` context path by default:

- Web UI session endpoints: `/user/login`, `/user/logout`, `/user/current`, etc.
- External API: `/api/user/*`; clients pass the server-issued session id in the `X-Managed-Session` header
- Management endpoints: `/manage/*`; system configuration and directory browsing require a Web UI session

## Security notes

- Change the default `admin/admin123` password before exposing the service.
- Repository and download endpoints currently do not perform explicit login checks. Keep the service on a trusted network or place it behind an authenticating reverse proxy.
- Subtitle download requires write permission on the video's directory; the application falls back to `../downloaded` when that directory is read-only.
- ASSRT quota errors and API failures are recorded in the SQLite download log.

## License

MIT. See [LICENSE](LICENSE).
