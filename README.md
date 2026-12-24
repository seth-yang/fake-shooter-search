# fake-shooter-search

[English](README.en_US.md)

一个自托管的字幕搜索与下载工具。它按计划扫描媒体仓库，通过 ASSRT 搜索匹配字幕，选择最合适的结果下载，并保存到视频文件同目录。DSI 3.0.2 内置的 embedded httpd 同时提供前端静态资源与后端接口，无需额外部署 Web 服务器。

## 功能特性

- 中文 Web UI：登录、用户管理、主题切换与首页概览
- 支持两种媒体仓库：**电影**（每部影片保留一个最佳匹配字幕）、**剧集**（压缩包内多集字幕全部保留）
- 调用 ASSRT 搜索与详情接口，Bearer Token 鉴权；文件名清洗与多候选搜索词回退
- 字幕格式优先级：`srt > ass > ssa > vtt > sub > idx > smi > sbv > ttml > sup`
- 语言优先级：中英双语、中文、繁英双语、繁体中文、英文
- ZIP/RAR 解压（ZIP 文件名自动尝试 UTF-8 / GB18030）
- Quartz 风格 6 位 cron 定时扫描；SQLite 保存下载历史与失败原因
- 内置目录浏览器，可选择仓库路径并限制可见根目录

## 1. 一键安装独立应用（裸机）

> [!WARNING]
> **安装脚本会修改系统软件：它会通过系统的包管理器为你的系统安装 Java 21 运行时和 `curl`，并需要 `sudo` / root 权限。**
> 自动识别 Debian/Ubuntu（apt）、Fedora/RHEL（dnf/yum）、Arch（pacman）、openSUSE（zypper）等发行版；对应安装的包为 `openjdk-21-jre-headless`（apt）、`java-21-openjdk-headless`（dnf/yum/zypper）、`jdk21-openjdk`（pacman）。请先确认可以接受安装上述系统包，再执行下面的命令。

```bash
curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-application.sh | bash
```

脚本会依次完成：安装 Java 21 JRE 与 curl → 从 GitHub Release 获取最新 `subtitle-finder.tar.gz` → 解压到 `$INSTALL_DIR`（默认 `$HOME/subtitle-finder`）→ 若指定了 `HTTP_PORT` 则改写 `conf/subtitle-finder.conf` → 自动启动应用 → 枚举本机 IPv4 地址并打印访问地址。

可用环境变量（加在命令前，例如 `HTTP_PORT=3000 curl ... | bash`）：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `INSTALL_DIR` | `$HOME/subtitle-finder` | 安装目录 |
| `HTTP_PORT` | `2280` | HTTP 监听端口，会写入 `conf/subtitle-finder.conf` |
| `VERSION` | 空（latest） | 指定 Release 版本号，如 `v1.0.0` |
| `APP_RELEASE_URL` | 自动解析 | 直接指定 `subtitle-finder.tar.gz` 下载地址 |
| `JAVA_PACKAGE` | 按发行版自动选择 | 覆盖要安装的 JRE 包名（apt: `openjdk-21-jre-headless`；dnf/yum/zypper: `java-21-openjdk-headless`；pacman: `jdk21-openjdk`） |

### 启停应用

安装后通过 `bin/` 下的管理脚本启停（Windows 使用 `subtitle-finder.bat`，命令相同）：

```bash
cd ~/subtitle-finder/bin
./subtitle-finder.sh start          # 后台启动，PID 写入 run/subtitle-finder.pid
./subtitle-finder.sh stop           # 优雅停止（--shutdown）
./subtitle-finder.sh restart        # 重启
./subtitle-finder.sh status         # 查看运行状态
./subtitle-finder.sh run            # 前台运行
./subtitle-finder.sh help           # 查看脚本帮助
```

`start` / `restart` 可附加参数直接透传给应用，例如 `./subtitle-finder.sh start -Dassrt.token=TOKEN`。默认 JVM 参数为 `-Xms128m -Xmx512m`，可通过 `JAVA_OPTS` 覆盖；`STOP_TIMEOUT` 控制优雅停机等待秒数（默认 30）。

安装完成后访问脚本输出的地址，或手动打开 `http://<主机>:2280/subtitle-finder/`。

## 2. 手动安装应用程序

> [!NOTE]
> 手动安装**不会**替你安装 Java。**请自行准备 Java 21 Runtime（JRE 21 或 JDK 21）**，否则程序无法启动。例如 Debian/Ubuntu：
> ```bash
> sudo apt -y install openjdk-21-jre-headless
> ```
> Windows 可从 Adoptium 等渠道安装 JDK 21，并确保 `java` 在 `PATH` 中或设置 `JAVA_HOME`。

从 GitHub Releases 下载 `subtitle-finder.tar.gz`（Linux/macOS）或 `subtitle-finder.zip`（Windows），两者内容一致且已包含前端产物 `webapp/`：

```bash
# Linux / macOS
mkdir -p "$HOME/subtitle-finder"
tar -xzf subtitle-finder.tar.gz -C "$HOME/subtitle-finder"
cd "$HOME/subtitle-finder/bin"
./subtitle-finder.sh start
```

Windows 下用资源管理器解压 `subtitle-finder.zip`，进入 `bin` 目录双击或执行：

```bat
subtitle-finder.bat start
```

解压后的目录结构：

```text
subtitle-finder/
├── bin/
│   ├── subtitle-finder.sh         # Linux / macOS / Git Bash 管理脚本
│   └── subtitle-finder.bat        # Windows 管理脚本
├── conf/
│   └── subtitle-finder.conf       # 主配置文件
├── lib/                           # 应用 jar 与全部 Maven 依赖
├── webapp/                        # 前端静态资源（已包含在发行包中）
├── database/                      # SQLite 数据库（持久化）
├── downloaded/                    # 媒体目录不可写时的回退目录
├── logs/
└── run/                           # PID 文件
```

启停命令同 [1. 的「启停应用」](#启停应用)。访问 `http://<主机>:2280/subtitle-finder/`。

## 3. 一键安装 Docker

> [!NOTE]
> 脚本会自动识别包管理器（apt / dnf / yum / pacman / zypper）。若目标环境**尚未安装 Docker**，脚本会自动安装 Docker 与 Docker Compose 并启用服务（需要 `sudo` / root 权限）；若已安装则直接使用。也可自行预先安装，例如 Debian/Ubuntu：
> ```bash
> sudo apt -y install docker.io docker-compose-v2
> sudo usermod -aG docker "$USER"   # 重新登录后生效
> ```

```bash
curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
```

脚本会把 `install-subtitle-finder.sh` 和 `docker/docker-compose.yml` 下载到 `$INSTALL_DIR`（默认 `$HOME/subtitle-finder`），从 GitHub Release 获取 `subtitle-finder.tar.gz`，组装构建上下文并写入 `.env`，然后构建镜像并启动容器。镜像只包含 JRE 和解压后的应用（前端在 `/opt/subtitle-finder/webapp`）；DSI 3.0.2 内置 httpd 在容器 2280 端口同时服务静态资源与 `/subtitle-finder/apis/` 接口，宿主机 `HTTP_PORT` 映射到容器 2280。

可用环境变量：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `INSTALL_DIR` | `$HOME/subtitle-finder` | 安装目录（含 `.env`、`docker-compose.yml`、`data/`、`media/`） |
| `HTTP_PORT` | `2280` | 宿主机映射端口 |
| `DATA_DIR` | `$INSTALL_DIR/data` | 持久化数据目录（database/logs/run/downloaded） |
| `MEDIA_HOST_DIR` | `$INSTALL_DIR/media` | 宿主机媒体目录（需事先存在，挂载到容器 `/media`） |
| `ASSRT_TOKEN` | 空 | ASSRT Token，也可登录后在设置中填写 |
| `TZ` | `Asia/Shanghai` | 时区 |
| `BRANCH` | `main` | 拉取安装脚本与 compose 的分支 |
| `APP_RELEASE_URL` | 自动解析 | 直接指定 `subtitle-finder.tar.gz` 下载地址 |

### 容器启停

```bash
cd ~/subtitle-finder
docker compose up -d              # 启动
docker compose down               # 停止并移除容器
docker compose logs -f subtitle-finder   # 查看日志
docker compose up -d --build      # 修改 .env 或镜像后重建并启动
```

请使用单实例部署：SQLite 与本地字幕写入不支持多副本共享状态。

## 4. 参数配置与示例

无论采用哪种安装方式，配置都围绕以下几处。

### 4.1 主配置文件 `conf/subtitle-finder.conf`

随发行包提供，DSI 启动时读取（也可通过 `-c /path/to/conf` 指定）。常用项：

```properties
# embedded httpd（同时服务前端与 API）
embedded.httpd.host            = 0.0.0.0
embedded.httpd.port            = 2280
embedded.httpd.context-path    = /subtitle-finder
embedded.httpd.base            = ../webapp
embedded.httpd.api-mapping     = /apis

embedded.httpd.websocket.enabled = off
dsi.embedded.httpd.managed.session.enabled = on
dsi.embedded.httpd.session.timeout         = 1800000
```

- 修改 `embedded.httpd.port` 即可更改监听端口（裸机一键安装的 `HTTP_PORT` 就是改写这一行）。
- `embedded.httpd.base` 默认 `../webapp`，即相对于 `bin/` 的上一级目录；`context-path` 需与前端资源前缀保持一致。

### 4.2 应用参数（系统属性 / 环境变量 / 数据库设置）

| 参数 | 系统属性 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| ASSRT Token | `-Dassrt.token=TOKEN` | `ASSRT_TOKEN` | 字幕搜索必需；也可在 Web UI「系统设置」配置 |
| 媒体根目录 | `-Dmedia.roots=/media,/data` | `MEDIA_ROOTS` | 逗号分隔，限制目录浏览器的可见范围；未配置时使用操作系统根目录 |
| 扫描计划 | Web UI「系统设置」`scanner.task.cron` | — | Quartz 风格 6 位 cron，默认 `0 3 * * * ?`（每天 03:00） |

Token 解析顺序：**数据库设置 → 系统属性 → 环境变量**（「系统设置」中修改后立即生效）。`MEDIA_ROOTS` 配置后，任何超出根目录（含通过 `..` 或符号链接逃逸）的路径都会被拒绝。

示例（裸机启动时注入）：

```bash
cd ~/subtitle-finder/bin
JAVA_OPTS="-Xms128m -Xmx512m -Dassrt.token=YOUR_TOKEN -Dmedia.roots=/media,/data" \
  ./subtitle-finder.sh restart
```

### 4.3 管理脚本环境变量

| 变量 | 说明 |
| --- | --- |
| `JAVA_HOME` / `JAVA` | 指定 Java 可执行文件 |
| `JAVA_OPTS` | JVM 参数（默认 `-Xms128m -Xmx512m`） |
| `MAIN_CLASS` | 覆盖主类 |
| `APP_CLASSPATH` | 覆盖 classpath（默认 `lib/*`） |
| `LIB_DIR`、`LOG_DIR`、`RUN_DIR`、`PID_FILE` | 覆盖运行时路径 |
| `CONSOLE_LOG` | 标准输出日志（`.bat` 另支持 `CONSOLE_ERR_LOG`） |
| `STOP_TIMEOUT` | 优雅停机等待秒数（默认 30） |

### 4.4 Docker 部署的 `.env` 示例

一键安装会在 `$INSTALL_DIR/.env` 生成配置；手动使用 compose 时可在 `docker/.env` 中覆盖默认值（相对路径相对于 `docker/` 目录解析）：

```dotenv
HTTP_PORT=2280
TZ=Asia/Shanghai
ASSRT_TOKEN=your-token
JAVA_OPTS=-Xms128m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8
MEDIA_ROOTS=/media
MEDIA_HOST_DIR=/path/on/host/to/media
DATA_DIR=./data
```

`database/`、`logs/`、`run/`、`downloaded/` 持久化在 `DATA_DIR` 下（不存在时自动创建）；`MEDIA_HOST_DIR` 指向的宿主机媒体目录必须事先存在，并在容器内通过 `/media` 访问。

### 4.5 访问与初始账号

```text
http://<主机>:2280/subtitle-finder/
用户名：admin
密码：admin123
```

首次登录后请**立即修改默认密码**。主要页面：首页、媒体仓库（增删改、强制下载、目录浏览）、系统设置（cron 与 ASSRT Token）、用户管理（管理员）。

## 5. 开发环境搭建与开发流程

### 环境要求

- JDK 21 或更高版本
- Maven 3.9+
- Node.js（支持 Vite 8，建议 Node 20.19+ / 22.12+）
- 一个 ASSRT API Token

### 后端

```bash
cd backend
mvn clean package -DskipTests
```

可在 IDE 中以 Maven 依赖 classpath 直接运行主类 `org.dreamwork.tools.subtitles.finder.SubtitleDownloader`。

### 前端开发服务器

另开一个终端：

```bash
cd subtitle-finder
npm install
npm run dev
```

Vite 默认在 `http://localhost:5173` 提供界面，并把 `/subtitle-finder/apis` 代理到 `http://127.0.0.1:2280`。可用环境变量调整：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `VITE_BACKEND_TARGET` | `http://127.0.0.1:2280` | 代理目标（后端地址） |
| `VITE_API_BASE` | `/subtitle-finder/apis` | API 基础路径，需与 `embedded.httpd.api-mapping` 一致 |
| `VITE_PUBLIC_BASE` | `/subtitle-finder` | 资源与路由基础路径，需与 `embedded.httpd.context-path` 一致 |

前端生产构建：

```bash
cd subtitle-finder
npm install
npm run build
```

产物在 `subtitle-finder/dist/`，复制到部署目录的 `webapp/` 下。

### 打 Release 包

在具备 Node.js、Maven、JDK 21 的开发机上：

```bash
# Linux / macOS / Git Bash
./build-release.sh

# Windows
build-release.bat
```

脚本会构建前端与后端，装配 `build/app/`（含 `webapp/`），并生成 `subtitle-finder.tar.gz` 与 `subtitle-finder.zip` 两个内容一致的发行包。把它们作为 GitHub Release 资产上传即可（安装脚本使用 `.tar.gz`，`.zip` 供 Windows 用户手动解压）。

### 一键构建 Docker 镜像

`docker/build-docker.sh` / `docker/build-docker.bat` 从当前检出（或 clone 的）仓库依次构建前端、后端和 Docker 镜像，只构建镜像、不启动容器。需要本机具备 Node.js、Java、Maven 和 Docker（`CLONE_MODE=clone` 时另需 `git`）：

```bash
docker/build-docker.sh          # Linux / macOS / Git Bash
```
```bat
docker\build-docker.bat         # Windows
```

常用覆盖：`CLONE_MODE=auto|local|clone`、`REPO_DIR`、`IMAGE=subtitle-finder:latest`、`MVN_CMD` / `MAVEN_HOME`、`KEEP_WORKDIR=1`。

### 典型开发流程

1. 配置 ASSRT Token（在 IDE 运行参数、环境变量或「系统设置」中）
2. 启动后端（IDE 运行主类，或组装发行包后 `bin/subtitle-finder.sh start`）
3. 启动前端 `npm run dev`，通过 `http://localhost:5173` 调试；API 由 Vite 代理到后端
4. 前端改动执行 `npm run build` 后同步到 `webapp/`，或重新运行 `build-release.sh` 生成完整发行包
5. 用 `subtitle-finder.sh restart` 重启服务验证

## HTTP API

所有接口默认位于 `/subtitle-finder` 上下文路径下：

- Web UI 会话接口：`/user/login`、`/user/logout`、`/user/current` 等
- 外部 API：`/api/user/*`，客户端在 `X-Managed-Session` 头中回传服务端签发的 session id
- 管理接口：`/manage/*`；系统配置与目录浏览接口要求 Web UI 登录态

## 安全提示

- 对外开放服务前，请务必修改默认 `admin/admin123` 密码。
- 当前版本的仓库管理与下载接口没有显式登录校验。请将服务限制在可信网络内，或在前面增加带鉴权的反向代理。
- 下载字幕需要对视频所在目录有写权限；目录只读时会回退到 `../downloaded`。
- ASSRT 配额错误与接口失败原因会写入 SQLite 下载日志。

## 许可证

MIT，详见 [LICENSE](LICENSE)。
