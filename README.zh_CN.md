# fake-shooter-search

[English](README.md)

一个自托管的字幕搜索与下载工具。它按计划扫描媒体仓库，通过 ASSRT 搜索匹配字幕，选择最合适的结果下载，并保存到视频文件同目录。

# 安装和运行
## 作为独立应用程序运行

作为独立应用程序运行时，不需要额外安装 Web 服务器：DSI 3.0.2 内置的 embedded httpd 会同时提供前端静态资源（含无扩展名的 SPA 路由）和 `/subtitle-finder/apis/` 后端接口。
您只需要 java 21 来运行后端程序：
```bash
sudo apt -y install openjdk-21-jre-headless
```

下载 `完整包` ([https://github.com/seth-yang/fake-shooter-search/releases/download/v1.0.0/subtitle-finder.tar.gz](https://github.com/seth-yang/fake-shooter-search/releases/download/v1.0.0/subtitle-finder.tar.gz))，其中已包含前端产物
```bash
cd $HOME
mkdir subtitle-finder-installer && cd subtitle-finder-installer 
wget -O subtitle-finder.tar.gz https://github.com/seth-yang/fake-shooter-search/releases/download/v1.0.0/subtitle-finder.tar.gz
tar zxf subtitle-finder.tar.gz -C ../subtitle-finder
../subtitle-finder/bin/subtitle-finder.sh start
```

前端位于 `$HOME/subtitle-finder/webapp`（即 `bin/` 的上一级 `webapp/`），由内置 httpd 直接提供，访问 `http://<主机>:56789/subtitle-finder/`。

## 一键安装 Docker

### 安装 docker 环境
若您还没有 docker 环境请先安装 docker
```bash
sudo apt -y install docker.io docker-compose
sudo usermod -aG docker ${USER}
sudo systemctl reboot
```
一键安装应用
```bash
curl -fsSL https://raw.githubusercontent.com/seth-yang/fake-shooter-search/main/install-subtitle-finder.sh | bash
```

安装脚本会把 `install-subtitle-finder.sh` 和 `docker/docker-compose.yml` 下载到 `$HOME/subtitle-finder`，再下载 GitHub Release 归档、构建运行镜像并启动容器。

- `subtitle-finder.tar.gz`（Windows 也可用 `subtitle-finder.zip`）：`bin/`、`conf/`、`lib/`、`webapp/`（`subtitle-finder/dist/` 的内容）、`database/`、`downloaded/`、`logs/`、`run/`

默认访问地址：`http://<主机>:2280/subtitle-finder/`

常用覆盖变量：`APP_RELEASE_URL`、`INSTALL_DIR`、`MEDIA_HOST_DIR`、`HTTP_PORT`、`ASSRT_TOKEN`、`TZ`、`BRANCH`。

## 构建 Release 产物

在具备 Node.js、Maven 和 JDK 21 的开发机上执行：

```bash
# Linux / macOS / Git Bash
./build-release.sh

# Windows
build-release.bat
```

脚本会生成 `./build/`、`./subtitle-finder.tar.gz` 和 `./subtitle-finder.zip`（均含 `webapp/`）。把它们作为 GitHub Release 资产上传即可。

## 功能特性

- 中文 Web UI：登录、用户管理、主题切换和首页概览
- 支持两种媒体仓库：
  - **电影仓库**：每部影片只保留一个最佳匹配字幕
  - **剧集仓库**：压缩包中包含的多集字幕会全部解压保留
- 调用 ASSRT 搜索与详情接口，使用 Bearer Token 鉴权
- 文件名清洗与多候选搜索词回退，兼顾双语、中英文混合命名
- 字幕格式优先级：`srt > ass > ssa > vtt > sub > idx > smi > sbv > ttml > sup`
- 语言优先级：中英双语、中文、繁英双语、繁体中文、英文
- 支持 ZIP/RAR 字幕包解压；ZIP 文件名编码会自动尝试 UTF-8 和 GB18030
- 使用 Quartz 风格 6 位 cron 表达式执行定时扫描
- SQLite 保存下载历史与失败原因
- 内置目录浏览器，可在新建仓库时点选目录，并可限制可见根目录

## 架构

| 层级 | 技术 |
| --- | --- |
| 后端 | Java 21、Maven、内嵌 HTTP 服务、SQLite |
| 前端 | Vue 3、Vite、Naive UI |
| 字幕来源 | ASSRT API |
| 运行形态 | 单个 Java 进程同时提供 API 和前端静态资源 |

## 环境要求

- JDK 21 或更高版本
- Maven 3.9+
- 支持 Vite 8 的 Node.js（建议 Node 20.19+ / 22.12+）
- ASSRT API Token

## 开发运行

启动后端：

```bash
cd backend
mvn clean package -DskipTests
```

可以在 IDE 中直接运行 `org.dreamwork.tools.subtitles.finder.SubtitleDownloader`（使用 Maven 依赖 classpath）；正式运行建议按下文准备好 `lib/` 目录，再使用管理脚本启动。

另开一个终端启动前端开发服务器：

```bash
cd subtitle-finder
npm install
npm run dev
```

Vite 默认在 `http://localhost:5173` 提供界面，并把 `/subtitle-finder/apis` 代理到 `http://127.0.0.1:56789`。可以用 `VITE_BACKEND_TARGET` 修改代理目标，用 `VITE_API_BASE` 修改 API 基础路径（默认 `/subtitle-finder/apis`），用 `VITE_PUBLIC_BASE` 修改静态资源与路由的基础路径（默认 `/subtitle-finder/`）。静态资源/路由前缀需与后端 context-path `/subtitle-finder`（以及内置 httpd 的 `webapp/` 静态目录）一致，API 前缀需与 `embedded.httpd.api-mapping`（默认 `/apis`）一致。

构建前端：

```bash
cd subtitle-finder
npm install
npm run build
```

把 `subtitle-finder/dist/` 中的内容复制到部署目录的 `webapp/` 下。

## 部署目录结构

脚本和默认配置假定应用按以下结构放置：

```text
subtitle-finder/
├── bin/
│   ├── subtitle-finder.sh
│   └── subtitle-finder.bat
├── conf/
│   └── subtitle-finder.conf
├── lib/                 # 应用 jar 与全部 Maven 依赖
├── webapp/              # subtitle-finder/dist/ 的内容
├── database/            # SQLite 数据库，需要持久化
├── downloaded/          # 媒体目录不可写时的回退目录
├── logs/
└── run/                 # PID 文件
```

Maven 项目没有配置 assembly/shade 插件。手动组装时，把构建得到的项目 jar 与所有依赖 jar 一起放入 `lib/`，并把 `backend/src/main/bin/` 和 `backend/src/main/conf/` 复制到同级目录。

## 管理脚本

在 `bin/` 目录下执行：

```bash
./subtitle-finder.sh start [args...]
./subtitle-finder.sh stop
./subtitle-finder.sh restart [args...]
./subtitle-finder.sh status
./subtitle-finder.sh run [args...]
```

Windows 使用 `subtitle-finder.bat`，命令相同。

- `start`：后台启动 Java，并把 PID 写入 `run/subtitle-finder.pid`
- `stop`：通过 `--shutdown` 优雅停止，最多等待 `STOP_TIMEOUT` 秒（默认 30）；脚本会强制 DSI 停止客户端解析到 loopback，并自动定位实际 `.shutdown-port` 所在目录（embedded-httpd 启动时可能修改 `java.io.tmpdir`）
- `run`：前台运行，适合容器使用
- 默认 JVM 参数为 `-Xms128m -Xmx512m`
- `help` 查看脚本帮助；其余参数（`--help`、`-h`、`-V`、DSI 选项等）都会原样透传给 DSI 程序

常用环境变量：

| 变量 | 作用 |
| --- | --- |
| `JAVA_HOME` / `JAVA` | 指定 Java 可执行文件 |
| `JAVA_OPTS` | JVM 参数 |
| `MAIN_CLASS` | 覆盖主类 |
| `APP_CLASSPATH` | 覆盖 classpath，默认 `lib/*` |
| `LIB_DIR`、`LOG_DIR`、`RUN_DIR`、`PID_FILE` | 覆盖运行时路径 |
| `CONSOLE_LOG` | 标准输出日志；批处理脚本还支持 `CONSOLE_ERR_LOG` |
| `STOP_TIMEOUT` | 优雅停机等待秒数 |

## Web UI

访问：

```text
http://<主机>:56789/subtitle-finder/   # 原生部署（或由 install-application.sh 设置 HTTP_PORT）
http://<主机>:2280/subtitle-finder/    # Docker Compose 部署（HTTP_PORT 映射到 56789）
```

初始管理员账号：

```text
用户名：admin
密码：admin123
```

首次登录后请立即修改密码。

主要页面：

- **首页**：快捷入口
- **媒体仓库**：新增/编辑/删除仓库、查看媒体文件、强制下载字幕、通过目录浏览器选择路径
- **系统设置**：修改扫描 cron 表达式与 ASSRT Token
- **用户管理**：新增/编辑用户、设置管理员与启用状态、修改密码（仅管理员可见）

默认扫描计划为 `0 3 * * * ?`（每天 03:00）。cron 使用 Quartz 风格 6 位表达式，例如 `0 0 7 * * ?`（每天 07:00）或 `0 0/5 * * * ?`（每 5 分钟）。非法表达式会被拒绝，原有计划保持不变。

## ASSRT Token

没有 Token 无法搜索字幕。可以在 **系统设置** 中配置，也可以在启动时提供：

- 系统属性：`-Dassrt.token=TOKEN`
- 环境变量：`ASSRT_TOKEN=TOKEN`
- SQLite 系统配置：`assrt.token`

解析顺序为：数据库配置 → 系统属性 → 环境变量。**系统设置** 中修改后立即生效。

## 媒体路径与目录浏览器

程序总是按**自身进程可见的文件系统**解析仓库路径：

- 原生部署：路径就是宿主机路径，目录浏览器可显示 Windows 盘符或 Unix 系统的 `/`
- Docker 部署：路径是容器内路径，宿主机媒体目录必须先挂载进容器

仓库表单中的“浏览...”按钮可以打开目录选择弹窗，支持切换根目录、进入子目录、返回上一级、刷新和选择当前目录。当前目录不可写时会给出警告。

如需限制可浏览范围，可用逗号分隔配置根目录：

```bash
# Linux/macOS
java -Dmedia.roots=/media,/data ...

# Windows
set MEDIA_ROOTS=D:\media,E:\shows
```

对应环境变量为 `MEDIA_ROOTS`。配置后，超出允许根目录的路径（包括通过 `..` 或符号链接逃逸的路径）都会被拒绝。未配置时使用操作系统根目录作为可浏览范围。

## Docker 说明

`docker/docker-compose.yml` 会通过 `docker/Dockerfile` 构建镜像。镜像只包含 JRE 和解压后的 Release 产物：`subtitle-finder.tar.gz` 解压到 `/opt/subtitle-finder`（前端在 `/opt/subtitle-finder/webapp`）。DSI 3.0.2 内置的 embedded httpd 在容器 56789 端口同时提供前端静态资源（含无扩展名的 SPA 路由）和 `/subtitle-finder/apis/` 后端接口，无需 nginx。宿主机 `HTTP_PORT` 映射到容器 56789 端口；只有持久化数据和媒体目录使用宿主机挂载。如果启用了 `user` 设置，镜像内文件会在构建时按 `APP_UID`/`APP_GID` 设置属主（Compose 会传入 `UID`/`GID`），但宿主机 `DATA_DIR` 目录仍需对该 UID/GID 可写。

手动构建前先执行 `./build-release.sh` 生成这两个包；Docker 构建阶段本身不需要 Node.js、Java 或 nginx。

需要覆盖默认值时，创建 `docker/.env`：

```dotenv
HTTP_PORT=2280
TZ=Asia/Shanghai
ASSRT_TOKEN=your-token
MEDIA_ROOTS=/media
MEDIA_HOST_DIR=D:\media
DATA_DIR=./data
```

启动服务：

```bash
cd docker
docker compose up -d --build
docker compose logs -f subtitle-finder
```

所有相对路径都相对于 `docker/` 目录解析。`database/`、`logs/`、`run/` 和 `downloaded/` 会持久化在 `DATA_DIR` 下，目录不存在时 Docker 会自动创建；`MEDIA_HOST_DIR` 指向的媒体目录必须已存在。请使用单实例部署：SQLite 和本地字幕写入不支持多个副本共享同一份状态。

## 一键构建 Docker 镜像

两个脚本默认直接使用**当前已 clone 的仓库**，跳过 clone，依次构建前端、后端和 Docker 镜像。如果脚本不在 Git 仓库中运行，或显式设置 `CLONE_MODE=clone`，才会克隆到临时目录并在完成后清理。

需要本机可用：Node.js/npm、Java、Docker 和 Maven（`mvn` 在 `PATH` 中，或设置 `MVN_CMD` / `MAVEN_HOME`）。clone 模式才需要 `git`。

Linux/macOS/Git Bash：

```bash
chmod +x docker/build-docker.sh  # 首次执行
docker/build-docker.sh
```

Windows 命令提示符：

```bat
docker\build-docker.bat
```

常用覆盖参数（shell / batch）：

```bash
export CLONE_MODE=local          # auto（默认） | local | clone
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

`CLONE_MODE=auto` 会检测当前目录是否为 Git 仓库：是则使用本地仓库，否则才 clone。clone 模式下可用 `KEEP_WORKDIR=1` 保留临时目录。脚本只构建镜像，不会启动容器。

## HTTP API

- Web UI 会话接口：`/user/login`、`/user/logout`、`/user/current` 等
- 外部 API：`/api/user/*`，客户端通过 `X-Managed-Session` 头回传服务端签发的 session id
- 管理接口：`/manage/*`；系统配置与目录浏览接口要求 Web UI 登录态

所有接口默认位于 `/subtitle-finder` 上下文路径下。

## 安全提示

- 对外开放服务前，请务必修改默认 `admin/admin123` 密码。
- 当前版本的仓库管理与下载接口没有显式登录校验。请将服务限制在可信网络内，或在前面增加带鉴权的反向代理。
- 下载字幕需要对视频所在目录有写权限；目录只读时会回退到 `../downloaded`。
- ASSRT 配额错误与接口失败原因会写入 SQLite 下载日志。

## 许可证

MIT，详见 [LICENSE](LICENSE)。
