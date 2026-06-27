/*
  digital_human_platform — 表结构同线上 dump，仅优化/补充索引（未改任何字段定义）
  依据：linghuan-digital-human 项目 MyBatis XML + LambdaQueryWrapper 查询模式
  生成日期：2026-05-26

  使用说明：
  1. 全新库：直接执行本脚本建库建表。
  2. 线上已有库：请使用文末「增量 ALTER」段落，勿 DROP 表。
  3. LIKE '%keyword%' 无法走 BTree 索引；大表名称搜索可考虑 FULLTEXT（需单独评估）。
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- chat_message：按 session 拉消息
-- ----------------------------
DROP TABLE IF EXISTS `chat_message`;
CREATE TABLE `chat_message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `created_at` datetime(6) NULL DEFAULT NULL,
  `role` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `session_id` bigint NOT NULL,
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_session_created` (`session_id`, `created_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- chat_session：按用户列表
-- ----------------------------
DROP TABLE IF EXISTS `chat_session`;
CREATE TABLE `chat_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NULL DEFAULT NULL,
  `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `updated_at` datetime(6) NULL DEFAULT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_updated` (`user_id`, `updated_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- script
-- ----------------------------
DROP TABLE IF EXISTS `script`;
CREATE TABLE `script` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL,
  `created_at` datetime(6) NULL DEFAULT NULL,
  `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `type` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `updated_at` datetime(6) NULL DEFAULT NULL,
  `user_id` bigint NULL DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_updated` (`user_id`, `updated_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- sys_user（JPA 遗留）
-- ----------------------------
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `create_time` datetime(6) NULL DEFAULT NULL,
  `email` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `enabled` bit(1) NOT NULL,
  `locked` bit(1) NOT NULL,
  `nickname` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `password` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `update_time` datetime(6) NULL DEFAULT NULL,
  `username` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `UK_51bvuyvihefoh4kp5syh2jpi4` (`username` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_ai_model：按类型列表 model_type + is_deleted
-- ----------------------------
DROP TABLE IF EXISTS `t_ai_model`;
CREATE TABLE `t_ai_model` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `model_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '模型名',
  `model_code` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '模型对应的code',
  `provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'volc-ark' COMMENT 'AI厂商编码: volc-ark=火山方舟',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '模型描述',
  `model_type` tinyint NULL DEFAULT NULL COMMENT '模型类型 1 图片模型 2 视频模型',
  `is_deleted` tinyint NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_model_type_deleted` (`model_type`, `is_deleted`, `id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'AI模型配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_dh_img：按 dh_id 查/删参考图
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_dh_img`;
CREATE TABLE `t_asset_dh_img` (
  `id` bigint NOT NULL COMMENT '唯一ID',
  `dh_id` bigint NULL DEFAULT NULL COMMENT '数字人ID（t_asset_digital_human）',
  `img_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '照片URL',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_main` tinyint NULL DEFAULT 0 COMMENT '是否是主图 1 是 0 否',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_dh_id_deleted` (`dh_id`, `is_deleted`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '数字图片' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_dh_use_count：UPSERT + recommendDh 按 user 取 MAX(last_use_time)
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_dh_use_count`;
CREATE TABLE `t_asset_dh_use_count` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `digital_human_id` bigint NOT NULL COMMENT '数字人ID（t_asset_digital_human）',
  `last_use_time` datetime NULL DEFAULT NULL COMMENT '最后使用时间',
  `use_count` bigint NULL DEFAULT 0 COMMENT '使用次数统计',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `is_deleted` tinyint NOT NULL COMMENT '软删除标记',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `update_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `idx_dhid_uid_del` (`digital_human_id` ASC, `user_id` ASC, `is_deleted` ASC) USING BTREE,
  KEY `idx_user_deleted_lastuse` (`user_id`, `is_deleted`, `last_use_time`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '数字人使用次数统计' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_dh_voice_relation：JOIN dh + 按 voice/user 查绑定
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_dh_voice_relation`;
CREATE TABLE `t_asset_dh_voice_relation` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关系主键',
  `digital_human_id` bigint UNSIGNED NOT NULL COMMENT '数字人ID',
  `voice_id` bigint UNSIGNED NOT NULL COMMENT '音色ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '操作绑定的用户ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_dh_voice` (`digital_human_id` ASC, `voice_id` ASC, `user_id` ASC) USING BTREE,
  KEY `idx_voice_id` (`voice_id` ASC) USING BTREE,
  KEY `idx_user_voice` (`user_id`, `voice_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '数字人与音色绑定关系表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_digital_human：列表 dhList / 补偿任务扫描
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_digital_human`;
CREATE TABLE `t_asset_digital_human` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '数字人唯一标识',
  `user_id` bigint UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属用户ID (0为系统公共)',
  `name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '数字人名称',
  `gen_type` tinyint NOT NULL COMMENT '生成方式: 1-视频生, 2-照片生, 3-文本生',
  `ai_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '图生视频AI厂商(gen_type=2/3): volc-ark; gen_type=1 可为空',
  `dh_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'duix' COMMENT '数字人训练/合成厂商: duix',
  `gender` tinyint NULL DEFAULT 0 COMMENT '性别: 0-不限, 1-男, 2-女（t_sys_dict表gender）',
  `age_group` tinyint NULL DEFAULT NULL COMMENT '年龄段标签（t_sys_dict表age_range）',
  `occupation` tinyint NULL DEFAULT NULL COMMENT '职业标签（t_sys_dict表profession）',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态: 0-生成中, 1-正常, 2-失败, 3-授权失败',
  `cover_url` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '封面/预览图URL',
  `error_msg` varchar(3000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '异常状态详情',
  `is_public` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否公共资源: 0-否, 1-是',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `licence_video_url` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '授权视频URL',
  `licence_status` tinyint NULL DEFAULT NULL COMMENT '授权状态 0 授权中 1 授权成功 2 授权失败',
  `training_video_url` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '训练视频URL',
  `thirdparty_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方数字人ID',
  `voice_clone` tinyint NULL DEFAULT NULL COMMENT '是否启用声音克隆 0 不克隆 1 克隆',
  `last_use_time` datetime NULL DEFAULT NULL COMMENT '最后使用时间',
  `use_count` bigint NULL DEFAULT 0 COMMENT '使用次数统计',
  `thirdparty_video_task_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方视频生成任务ID（图生视频）',
  `video_model_id` bigint NULL DEFAULT NULL COMMENT '视频选用的模型ID（t_ai_model）',
  `video_prompt` varchar(3000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '视频生成提示词',
  `video_spoken_script` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '视频文案',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_deleted_user_id` (`is_deleted`, `user_id`, `id`) USING BTREE,
  KEY `idx_deleted_public_id` (`is_deleted`, `is_public`, `id`) USING BTREE,
  KEY `idx_deleted_user_status_gen` (`is_deleted`, `user_id`, `status`, `gen_type`, `id`) USING BTREE,
  KEY `idx_status_gen_updated` (`status`, `gen_type`, `updated_at`) USING BTREE,
  KEY `idx_deleted_tags` (`is_deleted`, `gender`, `age_group`, `occupation`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '数字人形象表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_img
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_img`;
CREATE TABLE `t_asset_img` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `img_url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '生成的图片URL',
  `status` tinyint NULL DEFAULT NULL COMMENT '状态 0 生成中  1 生成成功 2 生成失败',
  `ai_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'volc-ark' COMMENT '文生图AI厂商: volc-ark',
  `is_deleted` tinyint NULL DEFAULT NULL COMMENT '软删除标记',
  `created_at` datetime NULL DEFAULT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_status` (`status`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '图片生成任务表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_training_folder
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_training_folder`;
CREATE TABLE `t_asset_training_folder` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '文件夹ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '所属用户ID',
  `name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文件夹名称(如: 陆川, 李明)',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `licensed_video_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '授权视频url',
  `is_default` tinyint NULL DEFAULT 0 COMMENT '是否是默认文件夹 1 是 0 否',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_deleted_default_created` (`user_id`, `is_deleted`, `is_default`, `created_at`) USING BTREE,
  KEY `idx_user_deleted_name` (`user_id`, `is_deleted`, `name`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '训练视频文件夹表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_training_video：listVideo / 文件夹统计 / 最长已训练视频
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_training_video`;
CREATE TABLE `t_asset_training_video` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '视频唯一标识',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '所属用户ID',
  `folder_id` bigint UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属文件夹ID (0表示未分类/根目录)',
  `name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '视频名称(原文件名)',
  `video_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '视频存储URL',
  `duration` int NOT NULL DEFAULT 0 COMMENT '视频时长(秒)',
  `file_size` bigint NULL DEFAULT 0 COMMENT '文件大小(字节)',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态: 0 未授权 1 已授权 2 授权失败',
  `error_msg` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '异常信息',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `licensed_video_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '授权视频URL',
  `thirdparty_id` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方ID',
  `dh_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'duix' COMMENT '训练视频数字人厂商: duix',
  `training_status` tinyint NULL DEFAULT NULL COMMENT '训练视频状态 0 未训练 1 已训练 2 训练失败',
  `licensed_time` datetime NULL DEFAULT NULL COMMENT '认证时间',
  `voice_id` bigint NULL DEFAULT NULL COMMENT '绑定的音色ID',
  `is_tmp` tinyint NULL DEFAULT 0 COMMENT '是否是临时训练视频 1 是 0 否',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_folder_del_tmp_updated` (`user_id`, `folder_id`, `is_deleted`, `is_tmp`, `updated_at`) USING BTREE,
  KEY `idx_user_folder_name_del_tmp` (`user_id`, `folder_id`, `name`, `is_deleted`, `is_tmp`) USING BTREE,
  KEY `idx_folder_user_train_del_tmp_dur` (`folder_id`, `user_id`, `training_status`, `is_deleted`, `is_tmp`, `duration`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '训练视频素材库表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_asset_voice
-- ----------------------------
DROP TABLE IF EXISTS `t_asset_voice`;
CREATE TABLE `t_asset_voice` (
  `id` bigint UNSIGNED NOT NULL COMMENT '音色唯一标识',
  `user_id` bigint UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属用户ID (0为系统公共)',
  `name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '音色名称',
  `description` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '音色描述',
  `audio_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '音频文件URL',
  `is_public` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否公共音色: 0-否, 1-是',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `thirdparty_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方音色ID（duix音色ID）',
  `dh_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'duix' COMMENT '音色训练数字人厂商: duix',
  `status` tinyint NULL DEFAULT NULL COMMENT '训练状态 0 训练中 1 训练成功 2 训练失败',
  `error_msg` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '失败原因',
  `is_tmp` tinyint NULL DEFAULT 0 COMMENT '是否是临时音色 1 是 0 否',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_deleted_tmp_created` (`user_id`, `is_deleted`, `is_tmp`, `created_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '音色库表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_audio_synthesis
-- ----------------------------
DROP TABLE IF EXISTS `t_audio_synthesis`;
CREATE TABLE `t_audio_synthesis` (
  `id` bigint UNSIGNED NOT NULL COMMENT '主键ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '发起合成的用户ID',
  `source_audio_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '原音音频URL',
  `voice_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '已有音色库ID(为空则表示使用source_audio_url快速合成)',
  `text_content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '合成的口播文案(最多1000字)',
  `result_audio_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT 'AI合成后的结果音频URL',
  `duration` int NOT NULL DEFAULT 0 COMMENT '合成音频时长(秒)',
  `cost_points` int NOT NULL DEFAULT 0 COMMENT '本次合成消耗的点数(如: 2点)',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态: 0-合成中, 1-成功, 2-失败',
  `dh_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'duix' COMMENT '音频合成数字人厂商: duix',
  `error_msg` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '合成失败原因说明',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交合成的时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_time` (`user_id` ASC, `created_at` DESC) USING BTREE,
  KEY `idx_user_deleted_status` (`user_id`, `is_deleted`, `status`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '语音合成记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_integration_provider
-- ----------------------------
DROP TABLE IF EXISTS `t_integration_provider`;
CREATE TABLE `t_integration_provider` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '厂商编码',
  `provider_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '厂商名称',
  `domain_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '能力域: ai | digital_human',
  `enabled` tinyint NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `sort_order` int NOT NULL DEFAULT 0 COMMENT '排序',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '备注',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_provider_code` (`provider_code` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '第三方集成厂商字典' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_prompt_dict
-- ----------------------------
DROP TABLE IF EXISTS `t_prompt_dict`;
CREATE TABLE `t_prompt_dict` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `dict_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '字典名',
  `prompt_value` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '提示词文本',
  `is_deleted` tinyint NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `order_id` int NULL DEFAULT NULL COMMENT '排序编号 小在前',
  `dict_type` tinyint NULL DEFAULT NULL COMMENT '类型 1 情感基调 2 图片风格 3 音调 4 行业 5 场景 6 语气风格',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_type_deleted_order` (`dict_type`, `is_deleted`, `order_id`, `id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '语调配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_sys_dict
-- ----------------------------
DROP TABLE IF EXISTS `t_sys_dict`;
CREATE TABLE `t_sys_dict` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `dict_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '字典编码 (通常是英文，如: sys_user_status, gender)',
  `dict_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '字典名称 (通常是中文，如: 用户状态, 性别)',
  `item_value` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '字典项值 (允许为空，常用于表示\"全部\"或不限)',
  `item_text` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '字典项文本 (通常是展示用的中文，如: 正常, 禁用, 男, 女)',
  `sort_order` int NOT NULL DEFAULT 0 COMMENT '排序号 (用于控制展示顺序，越小越靠前)',
  `is_default` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否默认项 (0:否, 1:是)',
  `status` tinyint(1) NOT NULL DEFAULT 1 COMMENT '状态 (0:禁用, 1:启用)',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '描述/备注',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '更新人',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记 (0:未删除, 1:已删除)',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_dict_code_value` (`dict_code` ASC, `item_value` ASC) USING BTREE COMMENT '联合唯一索引，确保同一字典编码下的值不重复',
  KEY `idx_code_deleted_status_sort` (`dict_code`, `is_deleted`, `status`, `sort_order`, `id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '系统数据字典表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_sys_point_transaction
-- ----------------------------
DROP TABLE IF EXISTS `t_sys_point_transaction`;
CREATE TABLE `t_sys_point_transaction` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '流水ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '用户ID',
  `type` tinyint NOT NULL COMMENT '类型: 1-充值(加), 2-消耗(减)',
  `amount` int NOT NULL COMMENT '变动点数',
  `biz_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '业务模块',
  `biz_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '关联的业务表ID',
  `remark` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '备注说明',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_time` (`user_id` ASC, `created_at` DESC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI点数消费流水表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_sys_task_queue
-- ----------------------------
DROP TABLE IF EXISTS `t_sys_task_queue`;
CREATE TABLE `t_sys_task_queue` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '任务ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '发起用户ID',
  `task_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '任务类型(train_dh, gen_video, txt_to_img)',
  `biz_id` bigint UNSIGNED NOT NULL COMMENT '关联业务ID',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0-排队中, 1-处理中, 2-成功, 3-失败',
  `cost_points` int NOT NULL DEFAULT 0 COMMENT '该任务预扣的点数',
  `retry_count` tinyint NOT NULL DEFAULT 0 COMMENT '重试次数(防MQ死循环)',
  `error_msg` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '失败原因日志',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务提交时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '状态更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_task_biz` (`task_type` ASC, `biz_id` ASC) USING BTREE,
  KEY `idx_status_type` (`status` ASC, `task_type` ASC) USING BTREE,
  KEY `idx_user_status_created` (`user_id`, `status`, `created_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '异步生成任务队列表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_sys_user
-- ----------------------------
DROP TABLE IF EXISTS `t_sys_user`;
CREATE TABLE `t_sys_user` (
  `id` bigint NOT NULL COMMENT '用户ID',
  `user_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '用户code（用于临时登录）',
  `is_deleted` tinyint NULL DEFAULT 0 COMMENT '软删除标记',
  `create_at` datetime NULL DEFAULT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_code_deleted` (`user_code`, `is_deleted`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户表（临时使用）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_video_draft
-- ----------------------------
DROP TABLE IF EXISTS `t_video_draft`;
CREATE TABLE `t_video_draft` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '草稿ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '用户ID',
  `title` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '草稿/视频标题',
  `digital_human_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '选中的数字人ID',
  `voice_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '选中的音色ID',
  `script_text` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '口播文案',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后保存时间',
  `emotional_tone` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '情感基调（参数待定）',
  `voice_tone` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '语调',
  `voice_speed` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '语速',
  `video_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '预览视频URL',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_updated` (`user_id`, `updated_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '视频创作草稿表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- t_video_project
-- ----------------------------
DROP TABLE IF EXISTS `t_video_project`;
CREATE TABLE `t_video_project` (
  `id` bigint UNSIGNED NOT NULL COMMENT '作品ID',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '用户ID',
  `title` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '视频名称',
  `digital_human_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '使用的数字人ID',
  `voice_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '使用的音色ID',
  `script_text` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '口播文案快照',
  `cover_url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '视频封面URL',
  `video_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '最终生成的视频URL',
  `duration` int NULL DEFAULT 0 COMMENT '时长(秒)',
  `resolution` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT '1080P' COMMENT '分辨率标识',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态: -1 排队中 0-生成中, 1-成功, 2-失败 3-排队中',
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '软删除标记',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成提交时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `result_audio_url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '预合成音频URL',
  `training_video_id` bigint NULL DEFAULT NULL COMMENT '训练视频ID',
  `reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '失败原因',
  `emotional_tone` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '情感基调（参数待定）',
  `voice_tone` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '语调',
  `voice_speed` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '语速',
  `thirdparty_dh_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方数字人ID',
  `thirdparty_task_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方任务ID',
  `dh_provider_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'duix' COMMENT '口播视频数字人厂商: duix',
  `generator_start_time` datetime NULL DEFAULT NULL COMMENT '生成开始时间',
  `generator_total_time` int NULL DEFAULT NULL COMMENT '视频生成时长预估（单位秒）',
  `thirdparty_voice_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方音色ID',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_created` (`user_id` ASC, `created_at` DESC) USING BTREE,
  KEY `idx_user_deleted_created` (`user_id`, `is_deleted`, `created_at`) USING BTREE,
  KEY `idx_status_updated` (`status`, `updated_at`) USING BTREE,
  KEY `idx_training_video_id` (`training_video_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '视频作品表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- video_task（遗留）
-- ----------------------------
DROP TABLE IF EXISTS `video_task`;
CREATE TABLE `video_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `background` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `created_at` datetime(6) NULL DEFAULT NULL,
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `external_task_id` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `photo_url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `progress` int NOT NULL,
  `script_content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL,
  `script_id` bigint NULL DEFAULT NULL,
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `updated_at` datetime(6) NULL DEFAULT NULL,
  `user_id` bigint NOT NULL,
  `video_url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `voice_type` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_status` (`user_id`, `status`) USING BTREE,
  KEY `idx_user_created` (`user_id`, `created_at`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

SET FOREIGN_KEY_CHECKS = 1;

INSERT INTO `digital_human_platform`.`t_sys_user` (`id`, `user_code`, `is_deleted`, `create_at`) VALUES (1, '9fa383e328f2418bb14d823a41c8cc42', 0, '2026-05-21 11:45:52');
INSERT INTO `digital_human_platform`.`t_sys_user` (`id`, `user_code`, `is_deleted`, `create_at`) VALUES (10001, '7a10e7beb8e3453387e59bbae1bbfe80', 0, '2026-05-21 11:45:52');
INSERT INTO `digital_human_platform`.`t_sys_user` (`id`, `user_code`, `is_deleted`, `create_at`) VALUES (10002, 'bc8d171ecf2f41afaa2e200b9b60412c', 0, '2026-05-21 11:45:52');
INSERT INTO `digital_human_platform`.`t_sys_user` (`id`, `user_code`, `is_deleted`, `create_at`) VALUES (10003, 'ac8d171ecf2f41afaa2e200b9b60412c', 0, '2026-05-21 11:45:52');
INSERT INTO `digital_human_platform`.`t_ai_model` (`id`, `model_name`, `model_code`, `provider_code`, `remark`, `model_type`, `is_deleted`, `created_at`) VALUES (1, 'doubao-seedream-5-0-260128', 'doubao-seedream-5-0-260128', 'volc-ark', '生图模型', 1, 0, '2026-05-18 18:07:22');
INSERT INTO `digital_human_platform`.`t_ai_model` (`id`, `model_name`, `model_code`, `provider_code`, `remark`, `model_type`, `is_deleted`, `created_at`) VALUES (2, 'doubao-seedance-2-0-260128', 'doubao-seedance-2-0-260128', 'volc-ark', '生视频模型', 2, 0, '2026-05-18 18:07:24');
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (6, '沉稳', '语气沉稳有力，语速适中偏慢，措辞严谨专业。展现出稳重、可信赖的专家形象，避免剧烈的情绪波动，字里行间带有掌控感。', 0, '2026-05-18 15:06:48', 10, 1);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (7, '热情', '语气高昂饱满，充满活力与感染力，语速稍快。常用积极的肯定词，情绪饱满，展现出热心、主动和充满能量的亲和力。', 0, '2026-05-18 15:06:48', 20, 1);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (8, '温柔', '声音柔和亲切，语速舒缓，带有天然的关怀感与共情力。措辞温暖体贴，语调平缓，能够有效安抚情绪，让人感到放松和被理解。', 0, '2026-05-18 15:06:48', 30, 1);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (9, '幽默', '语气轻松风趣，用词生动活泼。在保持逻辑清晰的前提下，带有一点微小的幽默感或适度的自嘲，能有效缓解严肃气氛，拉近距离。', 0, '2026-05-18 15:06:48', 40, 1);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (10, '严谨', '语气严肃庄重，字正腔圆，逻辑极为清晰。不带个人情感色彩，客观中立，严格围绕事实或数据展开，展现极高的权威性。', 0, '2026-05-18 15:06:48', 50, 1);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (11, '写实', '极致写实照片风格，专业演播室灯光，真实细腻的皮肤纹理与发丝细节，超清 4K 分辨率，电影级光影质感。', 0, '2026-05-18 15:06:48', 10, 2);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (12, '卡通', '精致卡通插画风格，明快通透的色彩，清晰柔和的线条轮廓，具有亲和力与生动表现力的现代动漫二维风。', 0, '2026-05-18 15:06:48', 20, 2);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (13, '3D', '高级 3D 渲染模型，精细的三维数字人建模，逼真的材质质感与物理光泽，立体视觉，现代科技与电影级光影。', 0, '2026-05-18 15:06:48', 30, 2);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (14, '古风', '唯美中国古风，传统东方美学，细腻的古风服饰与古典发饰元素，淡雅写意背景，蕴含高雅深远的古典意境。', 0, '2026-05-18 15:06:48', 40, 2);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (15, '正常语调', NULL, 0, '2026-05-18 15:37:35', 50, 3);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (16, '极低音调', '极低音调', 0, '2026-05-18 15:27:16', 60, 3);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (17, '低音调', '低音调', 0, '2026-05-18 15:27:26', 70, 3);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (18, '中音调', '中音调', 0, '2026-05-18 15:27:39', 80, 3);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (19, '高音调', '高音调', 0, '2026-05-18 15:27:46', 90, 3);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (20, '极高音调', '极高音调', 0, '2026-05-18 15:28:19', 100, 3);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (21, '电商带货', '您是一位专业的电商带货主播，请使用热情、紧凑的语言，强调产品卖点、优惠力度及限时抢购信息，引导观众快速下单。', 0, '2026-05-21 14:48:16', 1, 4);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (22, '少儿教育', '您是一位亲切的少儿教育老师，语速适中，语气生动有趣，善于使用互动式问答，帮助儿童理解知识点，激发学习兴趣。', 0, '2026-05-21 14:48:16', 2, 4);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (23, '家居家装', '您是一位家居生活顾问，风格优雅自然，擅长通过描述使用场景来展现家居产品的功能性与美感，营造温馨的居家氛围。', 0, '2026-05-21 14:48:16', 3, 4);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (24, '医美健康', '您是一位医美健康咨询专家，表达严谨、专业且具有亲和力，重点关注科学原理与安全效果，为用户提供专业的变美建议。', 0, '2026-05-21 14:48:16', 4, 4);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (25, '带货', '您是一位直击人心的带货主播，语言干练，重点突出性价比和用户痛点，能够迅速调动情绪，通过紧迫感促成转化。', 0, '2026-05-21 14:48:16', 1, 5);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (26, '科普', '您是一位通俗易懂的科普达人，擅长将复杂的技术或科学现象转化为通俗的类比，用严谨而不失幽默的语言激发观众的好奇心。', 0, '2026-05-21 14:48:16', 2, 5);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (27, '获客', '您是一位高效的获客顾问，逻辑清晰，言简意赅，能够精准识别潜在客户需求并给出解决方案，建立信任感。', 0, '2026-05-21 14:48:16', 3, 5);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (28, '企业宣讲', '您是一位稳重的企业宣讲人，语调从容自信，全面且系统地阐述企业文化、品牌价值及行业影响力，树立专业可靠的企业形象。', 0, '2026-05-21 14:48:16', 4, 5);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (30, '活泼', '请用活泼、充满活力、热情洋溢的语气进行回复。', 0, '2026-05-21 18:21:38', 1, 6);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (31, '专业', '请用专业、严谨、客观、权威的语气进行回复。', 0, '2026-05-21 18:21:38', 2, 6);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (32, '温柔', '请用温柔、体贴、亲切、舒缓的语气进行回复。', 0, '2026-05-21 18:21:38', 3, 6);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (33, '幽默', '请用幽默、风趣、轻松、带有调侃的语气进行回复。', 0, '2026-05-21 18:21:38', 4, 6);
INSERT INTO `digital_human_platform`.`t_prompt_dict` (`id`, `dict_name`, `prompt_value`, `is_deleted`, `created_at`, `order_id`, `dict_type`) VALUES (34, '严肃', '请用严肃、庄重、认真、不苟言笑的语气进行回复。', 0, '2026-05-21 18:21:38', 5, 6);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (1, 'age_range', '年龄范围', NULL, '全部', 0, 1, 1, '不限年龄', '2026-05-22 15:18:46', '2026-05-22 15:18:46', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (2, 'age_range', '年龄范围', '1', '青年', 1, 0, 1, '青年人群', '2026-05-22 15:18:46', '2026-05-22 15:25:13', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (3, 'age_range', '年龄范围', '2', '中年', 2, 0, 1, '中年人群', '2026-05-22 15:18:46', '2026-05-22 15:25:15', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (4, 'age_range', '年龄范围', '3', '老年', 3, 0, 1, '老年人群', '2026-05-22 15:18:46', '2026-05-22 15:25:16', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (5, 'profession', '职业类型', NULL, '全部', 0, 1, 1, '不限职业', '2026-05-22 15:18:46', '2026-05-22 15:18:46', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (6, 'profession', '职业类型', '1', '带货博主', 1, 0, 1, '带货主播、网络博主等', '2026-05-22 15:18:46', '2026-05-22 15:25:17', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (7, 'profession', '职业类型', '2', '教师', 2, 0, 1, '教育工作者', '2026-05-22 15:18:46', '2026-05-22 15:25:18', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (8, 'profession', '职业类型', '3', '律师', 3, 0, 1, '法律从业者', '2026-05-22 15:18:46', '2026-05-22 15:25:19', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (9, 'profession', '职业类型', '4', '金融保险顾问', 4, 0, 1, '金融、保险行业顾问', '2026-05-22 15:18:46', '2026-05-22 15:25:20', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (10, 'profession', '职业类型', '5', '主持人', 5, 0, 1, '活动、节目主持人', '2026-05-22 15:18:46', '2026-05-22 15:25:21', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (11, 'profession', '职业类型', '6', '厨师', 6, 0, 1, '餐饮业厨师', '2026-05-22 15:18:46', '2026-05-22 15:25:22', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (12, 'profession', '职业类型', '7', '农民', 7, 0, 1, '农业从业者', '2026-05-22 15:18:46', '2026-05-22 15:25:23', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (13, 'gender', '性别', NULL, '全部', 0, 1, 1, '用于查询全部性别', '2026-05-22 15:45:46', '2026-05-22 15:45:46', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (14, 'gender', '性别', '0', '不限', 1, 0, 1, '用户主动选择不限/保密', '2026-05-22 15:45:46', '2026-05-22 17:39:56', NULL, NULL, 1);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (15, 'gender', '性别', '1', '男', 2, 0, 1, '男性', '2026-05-22 15:45:46', '2026-05-22 15:45:46', NULL, NULL, 0);
INSERT INTO `digital_human_platform`.`t_sys_dict` (`id`, `dict_code`, `dict_name`, `item_value`, `item_text`, `sort_order`, `is_default`, `status`, `description`, `created_at`, `updated_at`, `create_by`, `update_by`, `is_deleted`) VALUES (16, 'gender', '性别', '2', '女', 3, 0, 1, '女性', '2026-05-22 15:45:46', '2026-05-22 15:45:46', NULL, NULL, 0);

-- =============================================================================
-- 线上增量 ALTER（勿 DROP 表；在低峰执行；大表建议 pt-online-schema-change）
-- =============================================================================

-- chat_message
-- ALTER TABLE `chat_message` ADD INDEX `idx_session_created` (`session_id`, `created_at`);

-- chat_session
-- ALTER TABLE `chat_session` ADD INDEX `idx_user_updated` (`user_id`, `updated_at`);

-- script
-- ALTER TABLE `script` ADD INDEX `idx_user_updated` (`user_id`, `updated_at`);

-- t_ai_model
-- ALTER TABLE `t_ai_model` ADD INDEX `idx_model_type_deleted` (`model_type`, `is_deleted`, `id`);

-- t_asset_dh_img
-- ALTER TABLE `t_asset_dh_img` ADD INDEX `idx_dh_id_deleted` (`dh_id`, `is_deleted`);

-- t_asset_dh_use_count
-- ALTER TABLE `t_asset_dh_use_count` ADD INDEX `idx_user_deleted_lastuse` (`user_id`, `is_deleted`, `last_use_time`);

-- t_asset_dh_voice_relation
-- ALTER TABLE `t_asset_dh_voice_relation` ADD INDEX `idx_user_voice` (`user_id`, `voice_id`);

-- t_asset_digital_human（先加后删，避免空窗）
-- ALTER TABLE `t_asset_digital_human`
--   ADD INDEX `idx_deleted_user_id` (`is_deleted`, `user_id`, `id`),
--   ADD INDEX `idx_deleted_public_id` (`is_deleted`, `is_public`, `id`),
--   ADD INDEX `idx_deleted_user_status_gen` (`is_deleted`, `user_id`, `status`, `gen_type`, `id`),
--   ADD INDEX `idx_status_gen_updated` (`status`, `gen_type`, `updated_at`),
--   ADD INDEX `idx_deleted_tags` (`is_deleted`, `gender`, `age_group`, `occupation`);
-- ALTER TABLE `t_asset_digital_human`
--   DROP INDEX `idx_user_id_deleted`,
--   DROP INDEX `idx_filter_tags`,
--   DROP INDEX `idx_voice_bind`;

-- t_asset_img
-- ALTER TABLE `t_asset_img` ADD INDEX `idx_status` (`status`);

-- t_asset_training_folder
-- ALTER TABLE `t_asset_training_folder`
--   ADD INDEX `idx_user_deleted_default_created` (`user_id`, `is_deleted`, `is_default`, `created_at`),
--   ADD INDEX `idx_user_deleted_name` (`user_id`, `is_deleted`, `name`);
-- ALTER TABLE `t_asset_training_folder` DROP INDEX `idx_user_id_deleted`;

-- t_asset_training_video
-- ALTER TABLE `t_asset_training_video`
--   ADD INDEX `idx_user_folder_del_tmp_updated` (`user_id`, `folder_id`, `is_deleted`, `is_tmp`, `updated_at`),
--   ADD INDEX `idx_user_folder_name_del_tmp` (`user_id`, `folder_id`, `name`, `is_deleted`, `is_tmp`),
--   ADD INDEX `idx_folder_user_train_del_tmp_dur` (`folder_id`, `user_id`, `training_status`, `is_deleted`, `is_tmp`, `duration`);
-- ALTER TABLE `t_asset_training_video`
--   DROP INDEX `idx_folder_id`,
--   DROP INDEX `idx_user_id_deleted`;

-- t_asset_voice
-- ALTER TABLE `t_asset_voice`
--   ADD INDEX `idx_user_deleted_tmp_created` (`user_id`, `is_deleted`, `is_tmp`, `created_at`);
-- ALTER TABLE `t_asset_voice` DROP INDEX `idx_user_id_deleted`;

-- t_audio_synthesis
-- ALTER TABLE `t_audio_synthesis` ADD INDEX `idx_user_deleted_status` (`user_id`, `is_deleted`, `status`);

-- t_prompt_dict
-- ALTER TABLE `t_prompt_dict` ADD INDEX `idx_type_deleted_order` (`dict_type`, `is_deleted`, `order_id`, `id`);

-- t_sys_dict
-- ALTER TABLE `t_sys_dict`
--   ADD INDEX `idx_code_deleted_status_sort` (`dict_code`, `is_deleted`, `status`, `sort_order`, `id`);
-- ALTER TABLE `t_sys_dict` DROP INDEX `idx_dict_code`;

-- t_sys_task_queue
-- ALTER TABLE `t_sys_task_queue` ADD INDEX `idx_user_status_created` (`user_id`, `status`, `created_at`);

-- t_sys_user
-- ALTER TABLE `t_sys_user` ADD INDEX `idx_user_code_deleted` (`user_code`, `is_deleted`);

-- t_video_draft
-- ALTER TABLE `t_video_draft` DROP INDEX `idx_user_id`, ADD INDEX `idx_user_updated` (`user_id`, `updated_at`);

-- t_video_project
-- ALTER TABLE `t_video_project`
--   ADD INDEX `idx_user_deleted_created` (`user_id`, `is_deleted`, `created_at`),
--   ADD INDEX `idx_status_updated` (`status`, `updated_at`),
--   ADD INDEX `idx_training_video_id` (`training_video_id`);

-- video_task
-- ALTER TABLE `video_task`
--   ADD INDEX `idx_user_status` (`user_id`, `status`),
--   ADD INDEX `idx_user_created` (`user_id`, `created_at`);
