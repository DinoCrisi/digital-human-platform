#!/usr/bin/env bash

# ==============================================================================
# 脚本名称: init_digital_human_env.sh
# 功能描述: 一键初始化数字人平台 Docker 部署的目录结构与核心配置文件
# ==============================================================================

# 1. 定义基础目录 (需与 Jenkins 中的 REMOTE_BASE_DIR 保持一致)
BASE_DIR="/home/admin/digitalhuman"

echo "🚀 开始初始化数字人平台运行环境..."
echo "📂 目标基础目录: ${BASE_DIR}"

# 2. 创建目录结构
mkdir -p "${BASE_DIR}/web-app/config"
mkdir -p "${BASE_DIR}/schedule-app/config"
echo "✅ 目录结构创建完成"

# 3. 写入 docker-compose.yml 配置文件
# 注意：使用 'EOF' (带单引号) 可以防止 Shell 提前解析文件内的 ${ACTIVE_PROFILE} 变量
cat << 'EOF' > "${BASE_DIR}/docker-compose.yml"
version: '3.8'

services:
  # ==========================================
  # 1. Web 服务 (Playwright 专属环境)
  # ==========================================
  digitalhuman-web:
    # 必须保持为 v1.40.0-jammy 避免与项目 pom.xml 中的 Playwright 版本冲突
    image: mcr.microsoft.com/playwright/java:v1.40.0-jammy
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
EOF
echo "✅ docker-compose.yml 配置文件写入完成"

# 4. 写入 .env 环境变量文件 (默认配置为 test 环境)
cat << 'EOF' > "${BASE_DIR}/.env"
ACTIVE_PROFILE=test
EOF
echo "✅ .env 环境变量文件写入完成 (默认为 test 环境)"

# 5. 设置合理的权限 (可选)
chmod -R 755 "${BASE_DIR}"
chmod 644 "${BASE_DIR}/docker-compose.yml"
chmod 644 "${BASE_DIR}/.env"

echo "======================================================"
echo "🎉 初始化成功！"
echo "👉 请使用 'cd ${BASE_DIR}' 进入主目录。"
echo "👉 如果需要切换到生产环境，请修改 ${BASE_DIR}/.env 文件中的 ACTIVE_PROFILE=prod"
echo "👉 接下来您可以前往 Jenkins 触发一次构建，Jenkins 会自动将 jar 包发送到这里并拉起服务。"
echo "======================================================"
