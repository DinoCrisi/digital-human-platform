# 数字人平台（Digital Human Platform）部署与架构指南

本文档旨在为运维人员提供数字人平台（Web 服务与定时任务服务）在 Linux 测试环境/生产环境下的统一部署方案说明。

本方案已全面拥抱 Docker 化部署，实现了**环境解耦、免脚本维护、全自动化的 CI/CD 流程**。

## 1. 架构与目录结构

数字人平台分为两个核心微服务，它们运行在同一台宿主机上，通过 Docker Compose 统一管理：

- **Web 服务 (端口 19000)**：包含 Playwright 自动化抓取能力，必须运行在特定的 Ubuntu (Jammy) + JDK17 镜像内。
- **Schedule 服务 (端口 19100)**：普通的定时任务，运行在轻量级的 JDK17 JRE 环境中。

### 1.1 服务器标准目录结构

请在目标服务器（例如 `/home/admin/digitalhuman`，需与 Jenkins 配置的 `REMOTE_BASE_DIR` 保持一致）初始化以下目录结构：

```
/home/admin/digitalhuman/
├── docker-compose.yml       # 核心：Docker 容器编排配置文件
├── .env                     # 核心：控制环境变量（test/prod等）
├── web-app/                 # Web 服务挂载目录
│   ├── config/              # 存放 application-*.yml
│   └── lingying-web-*.jar   # Web 服务程序包
└── schedule-app/            # Schedule 服务挂载目录
    ├── config/              # 存放 application-*.yml
    └── lingying-schedule-*.jar # 定时任务程序包
```

> **注意**：运维人员首次部署时，需**手动创建**好 `web-app` 和 `schedule-app` 文件夹，并放置好 `docker-compose.yml` 和 `.env`。后续版本的 `jar` 包更新由 Jenkins 自动推送至相应子目录并完成无缝替换。

## 2. 核心配置文件

### 2.1 Docker Compose 编排 (`docker-compose.yml`)

此文件定义了两个服务的运行环境、端口映射和卷挂载。请将此文件放置在 `/home/admin/digitalhuman/` 根目录下。

```
version: '3.8'

services:
  # ==========================================
  # 1. Web 服务 (Playwright 专属环境)
  # ==========================================
  digitalhuman-web:
    # 必须保持为 v1.40.0-jammy 避免与项目 pom.xml 中的 Playwright 版本冲突
    image: [mcr.microsoft.com/playwright/java:v1.40.0-jammy](https://mcr.microsoft.com/playwright/java:v1.40.0-jammy)
    container_name: digitalhuman-web
    environment:
      - TZ=Asia/Shanghai
      - LANG=C.UTF-8
      - PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1
      # 动态读取外部环境变量
      - SPRING_PROFILES_ACTIVE=${ACTIVE_PROFILE:-test}
    volumes:
      - ./web-app:/workspace
    working_dir: /workspace
    command: sh -c "java -jar lingying-web-*.jar"
    restart: always
    ports:
      - "19000:19000"

  # ==========================================
  # 2. Schedule 服务 (轻量级普通 JDK 环境)
  # ==========================================
  digitalhuman-schedule:
    image: eclipse-temurin:17-jre-jammy
    container_name: digitalhuman-schedule
    environment:
      - TZ=Asia/Shanghai
      - LANG=C.UTF-8
      - SPRING_PROFILES_ACTIVE=${ACTIVE_PROFILE:-test}
    volumes:
      - ./schedule-app:/workspace
    working_dir: /workspace
    command: sh -c "java -jar lingying-schedule-*.jar"
    restart: always
    ports:
      - "19100:19100"
```

### 2.2 环境变量文件 (`.env`)

在 `docker-compose.yml` 同级目录创建 `.env` 隐藏文件。该文件用于控制 Spring Boot 激活哪个 Profile（test 还是 prod）。

**测试环境配置 (`.env`)**

```
ACTIVE_PROFILE=test
```

**生产环境配置 (`.env`)**

```
ACTIVE_PROFILE=prod
```

## 3. Jenkins 持续集成与部署 (CI/CD) 交互说明

Jenkins Pipeline 负责拉取代码、编译构建、通过 SSH 推送文件以及执行重启命令。**当前流程已完全摒弃传统的 `sh` 启停脚本。**

### 3.1 自动部署流程

1. **构建 (Build)**: Jenkins 自动使用 Maven 打包指定模块。
2. **推送 (Deploy)**:
   - 将生成的 `jar` 包推送到对应环境服务器的 `/home/admin/digitalhuman/<模块名>-app/` 目录。
   - 将对应的 `application.yml` 推送到 `/home/admin/digitalhuman/<模块名>-app/config/`。
3. **重启 (Restart)**:
   - Jenkins SSH 登录服务器，进入对应模块子目录。
   - **清理防冲突破坏逻辑**：自动执行清理命令，保证对应目录下**永远只有最新上传的 1 个 JAR 包**（因 `docker-compose` 启动命令使用了 `*.jar` 通配符）。
   - 退回主目录，执行 `docker compose restart <容器名>` 完成无缝重启。

### 3.2 运维配合事项

- **SSH 配置**: 确保 Jenkins 的 SSH Publisher 插件中配置的 Server 指向正确的服务器，并且其 `Remote Directory` 配置正确（建议统一入口配置为 `/home/admin/digitalhuman` 或服务器根目录 `/`）。
- **Docker 权限**: 确保被 SSH 登录的用户（如 `admin` 或 `root`）拥有执行 `docker` 及 `docker compose` 命令的权限。

## 4. 日常运维命令速查表

> 💡 执行以下命令前，请先进入主目录：`cd /home/admin/digitalhuman`

- **初次启动/全量更新启动所有服务** (会自动读取 `.env` 并拉取相关镜像)

  ```
  docker compose up -d
  ```

- **查看服务运行状态**

  ```
  docker compose ps
  ```

- **查看 Web 服务实时日志** (按 `Ctrl+C` 退出跟踪)

  ```
  docker compose logs -f digitalhuman-web
  ```

- **查看 Schedule 服务实时日志**

  ```
  docker compose logs -f digitalhuman-schedule
  ```

- **单独重启指定服务** (一般由 Jenkins 自动触发，特殊情况可手动执行)

  ```
  docker compose restart digitalhuman-web
  # 或
  docker compose restart digitalhuman-schedule
  ```

- **停止并移除所有容器** (⚠️ 不会删除挂载的 jar 包和日志数据，通常用于重置 Docker 网络)

  ```
  docker compose down
  ```