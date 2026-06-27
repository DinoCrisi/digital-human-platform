pipeline {
    agent any

    parameters {
        choice(
                name: 'BUILD_MODULE',
                choices: ['web', 'schedule', 'all'],
                description: '选择要构建和部署的模块（web: 前端接口服务, schedule: 定时任务）'
        )
        // APP_VERSION 参数在 Jenkins 任务界面添加（String Parameter，留空则自动生成）
    }

    tools {
        maven 'maven-3.9.6'
        jdk 'jdk17'
    }

    // 定义服务器上的基础部署目录 (需与您放置 docker-compose.yml 的位置一致)
    environment {
        REMOTE_BASE_DIR = '/home/admin/digitalhuman'
    }

    stages {
        stage('Checkout') {
            steps {
                git branch: 'test',
                        url: 'https://gitea-console.huashiruida.com/develop/digital-human-platform.git',
                        credentialsId: 'gitea-dev-key'
            }
        }

        stage('Prepare Version') {
            steps {
                script {
                    if (params.APP_VERSION?.trim().isEmpty()) {
                        env.APP_VERSION = "1.0.${BUILD_NUMBER}"
                        echo "未提供版本号，已自动生成: ${env.APP_VERSION}"
                    } else {
                        env.APP_VERSION = params.APP_VERSION
                        echo "使用指定版本号: ${env.APP_VERSION}"
                    }
                }
            }
        }

        stage('Build All Modules (Install Dependencies)') {
            steps {
                echo "📦 构建整个多模块项目以确保内部依赖可用..."
                sh "mvn clean install -DskipTests --batch-mode -Dmaven.javadoc.skip=true"
            }
        }

        stage('Package Target Module(s)') {
            steps {
                script {
                    def modules = params.BUILD_MODULE == 'all' ? ['web', 'schedule'] : [params.BUILD_MODULE]
                    for (mod in modules) {
                        dir("lingying-${mod}") {
                            echo "🎯 重新打包模块: lingying-${mod}（版本: ${env.APP_VERSION}）"
                            sh "mvn clean package -DskipTests --batch-mode"
                        }
                    }
                }
            }
        }

        stage('Deploy JAR + Config to Server') {
            steps {
                script {
                    def moduleMap = [
                            web: [
                                    moduleName     : 'web',
                                    sshConfig      : 'human-web-test',
                                    moduleDir      : 'lingying-web',
                                    configSource   : 'lingying-web/src/main/resources/application-test.yml',
                                    removePrefixCfg: 'lingying-web/src/main/resources',
                                    remoteSubDir   : 'web-app'
                            ],
                            schedule: [
                                    moduleName     : 'schedule',
                                    sshConfig      : 'human-schedule-test',
                                    moduleDir      : 'lingying-schedule',
                                    configSource   : 'lingying-schedule/src/main/resources/application-test.yml',
                                    removePrefixCfg: 'lingying-schedule/src/main/resources',
                                    remoteSubDir   : 'schedule-app'
                            ]
                    ]

                    def modulesToDeploy = params.BUILD_MODULE == 'all' ? ['web', 'schedule'] : [params.BUILD_MODULE]
                    for (mod in modulesToDeploy) {
                        def cfg = moduleMap[mod]
                        def targetDir = "${cfg.moduleDir}/target"
                        // 查找生成的 jar 文件
                        def jarFile = findFiles(glob: "${targetDir}/lingying-${mod}-*.jar")
                                .find { f -> !f.name.contains('-sources') && !f.name.contains('-original') }
                        if (!jarFile) {
                            error "❌ 未找到 ${mod} 模块的 JAR 文件，路径: ${targetDir}"
                        }
                        def jarPath = "${targetDir}/${jarFile.name}"
                        echo "✅ 找到 JAR 文件: ${jarPath}"

                        sshPublisher(publishers: [
                                sshPublisherDesc(
                                        configName: cfg.sshConfig,
                                        transfers: [
                                                // 1. [新增] 部署前先在远程服务器上备份当前的 JAR 包和配置文件
                                                sshTransfer(
                                                        execCommand: """
                                                            mkdir -p ${env.REMOTE_BASE_DIR}/${cfg.remoteSubDir}/backup
                                                            cd ${env.REMOTE_BASE_DIR}/${cfg.remoteSubDir}
                                                            
                                                            echo "=== 📦 准备部署，开始备份旧版本 ${cfg.moduleName} ==="
                                                            CURRENT_JAR=\$(ls -t lingying-${mod}-*.jar 2>/dev/null | head -n 1)
                                                            if [ -n "\$CURRENT_JAR" ]; then
                                                                cp -f \$CURRENT_JAR backup/\$CURRENT_JAR.bak
                                                                echo "\$CURRENT_JAR" > backup/latest_backup.txt
                                                                echo "  ✅ 已备份 JAR: \$CURRENT_JAR"
                                                            else
                                                                echo "  ⚠️ 未找到旧的 JAR 包，跳过备份"
                                                                rm -f backup/latest_backup.txt
                                                            fi
                                                            
                                                            if [ -d "config" ]; then
                                                                rm -rf backup/config_bak
                                                                cp -r config backup/config_bak
                                                                echo "  ✅ 已备份配置文件目录"
                                                            fi
                                                        """
                                                ),
                                                // 2. 传输新的 JAR 包
                                                sshTransfer(
                                                        sourceFiles: jarPath,
                                                        removePrefix: targetDir,
                                                        remoteDirectory: "${cfg.remoteSubDir}"
                                                ),
                                                // 3. 传输新的配置文件
                                                sshTransfer(
                                                        sourceFiles: cfg.configSource,
                                                        removePrefix: cfg.removePrefixCfg,
                                                        remoteDirectory: "${cfg.remoteSubDir}/config"
                                                )
                                        ]
                                )
                        ])
                        echo "✅ ${cfg.moduleName} 模块部署完成"
                    }
                }
            }
        }

        stage('Restart Docker Service') {
            steps {
                script {
                    def restartMap = [
                            web: [
                                    moduleName   : 'web',
                                    sshConfig    : 'human-web-test',
                                    remoteSubDir : 'web-app',
                                    jarPattern   : 'lingying-web-*.jar',
                                    containerName: 'digitalhuman-web'
                            ],
                            schedule: [
                                    moduleName   : 'schedule',
                                    sshConfig    : 'human-schedule-test',
                                    remoteSubDir : 'schedule-app',
                                    jarPattern   : 'lingying-schedule-*.jar',
                                    containerName: 'digitalhuman-schedule'
                            ]
                    ]

                    def modulesToRestart = params.BUILD_MODULE == 'all' ? ['web', 'schedule'] : [params.BUILD_MODULE]
                    for (mod in modulesToRestart) {
                        def cfg = restartMap[mod]
                        echo "🔄 正在使用 Docker 重启模块: ${cfg.moduleName}"

                        sshPublisher(publishers: [
                                sshPublisherDesc(
                                        configName: cfg.sshConfig,
                                        transfers: [
                                                // [新增] 包含了健康检查与失败自动回滚逻辑的 Shell 脚本
                                                sshTransfer(
                                                        execCommand: """
                                                            cd ${env.REMOTE_BASE_DIR}
                                                            echo "=== 🚀 正在重启容器: ${cfg.containerName} ==="
                                                            docker compose restart ${cfg.containerName}
                                                            
                                                            # 根据 SpringBoot 实际启动时间，可调整等待时长 (这里默认 30 秒)
                                                            echo "=== ⏳ 等待 30 秒以进行服务健康检查 ==="
                                                            sleep 30
                                                            
                                                            IS_RUNNING=\$(docker inspect -f '{{.State.Running}}' ${cfg.containerName} 2>/dev/null)
                                                            IS_RESTARTING=\$(docker inspect -f '{{.State.Restarting}}' ${cfg.containerName} 2>/dev/null)
                                                            
                                                            if [ "\$IS_RUNNING" == "true" ] && [ "\$IS_RESTARTING" == "false" ]; then
                                                                echo "=== ✅ 健康检查通过: ${cfg.moduleName} 启动成功并稳定运行 ==="
                                                                cd ${env.REMOTE_BASE_DIR}/${cfg.remoteSubDir}
                                                                echo "=== 🧹 清理历史包（仅保留最新 1 个，不影响 backup 目录） ==="
                                                                ls -t ${cfg.jarPattern} 2>/dev/null | tail -n +2 | xargs -r rm -f
                                                            else
                                                                echo "=== ❌ 异常: ${cfg.moduleName} 启动失败 (Running: \$IS_RUNNING)，准备开始回滚操作！ ==="
                                                                cd ${env.REMOTE_BASE_DIR}/${cfg.remoteSubDir}
                                                                
                                                                # 找到刚刚传上来的可能导致失败的最新 JAR 包
                                                                BAD_JAR=\$(ls -t ${cfg.jarPattern} 2>/dev/null | head -n 1)
                                                                
                                                                if [ -f backup/latest_backup.txt ]; then
                                                                    BACKUP_JAR=\$(cat backup/latest_backup.txt)
                                                                    if [ -f "backup/\$BACKUP_JAR.bak" ]; then
                                                                        echo "=== ⏪ 1. 正在将 JAR 包回滚至版本: \$BACKUP_JAR ==="
                                                                        rm -f \$BAD_JAR
                                                                        cp -f backup/\$BACKUP_JAR.bak \$BACKUP_JAR
                                                                        
                                                                        if [ -d "backup/config_bak" ]; then
                                                                            echo "=== ⏪ 2. 正在回滚配置文件 ==="
                                                                            rm -rf config
                                                                            cp -r backup/config_bak config
                                                                        fi
                                                                        
                                                                        echo "=== 🔄 3. 再次重启容器以恢复旧版本 ==="
                                                                        cd ${env.REMOTE_BASE_DIR}
                                                                        docker compose restart ${cfg.containerName}
                                                                        echo "=== ⚠️ 回滚指令已下发，本次部署将被标记为失败 ==="
                                                                        exit 1
                                                                    else
                                                                        echo "=== ❌ 灾难: 找到了备份记录，但备份文件不存在，无法回滚！ ==="
                                                                        exit 1
                                                                    fi
                                                                else
                                                                    echo "=== ❌ 错误: 未找到旧版本的备份记录，无法进行回滚！ ==="
                                                                    exit 1
                                                                fi
                                                            fi
                                                        """
                                                )
                                        ]
                                )
                        ])
                    }
                }
            }
        }
    }

    post {
        success {
            echo "✅ 🚀 构建、部署、Docker容器重启全部成功完成！"
        }
        failure {
            echo "❌ 💣 构建或部署失败（或服务启动异常触发了自动回滚），请检查 Jenkins 日志！"
        }
    }
}