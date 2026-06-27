-- 销售创作台 · 文案智囊持久化（方案 C + DB 热 / OSS 冷）
-- 全新库可整段执行；线上已有库请按需执行 CREATE TABLE

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `t_sales_creative_session` (
  `id` bigint NOT NULL COMMENT '会话ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `title` varchar(200) DEFAULT NULL COMMENT '会话标题',
  `last_params_json` json DEFAULT NULL COMMENT '最近参数栏快照',
  `archive_status` varchar(20) NOT NULL DEFAULT 'hot' COMMENT 'hot|archiving|archived',
  `oss_archive_key` varchar(512) DEFAULT NULL COMMENT 'OSS 冷归档对象 key',
  `oss_archive_url` varchar(1024) DEFAULT NULL COMMENT 'OSS 冷归档访问 URL',
  `archive_checksum` varchar(64) DEFAULT NULL COMMENT '归档包校验',
  `message_count` int NOT NULL DEFAULT 0 COMMENT '消息条数冗余',
  `last_access_at` datetime NOT NULL COMMENT '最后访问时间',
  `last_message_at` datetime DEFAULT NULL COMMENT '最后消息时间',
  `archived_at` datetime DEFAULT NULL COMMENT '归档完成时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_biz_date` (`user_id`, `biz_date`),
  KEY `idx_user_updated` (`user_id`, `updated_at`),
  KEY `idx_archive_scan` (`archive_status`, `last_access_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='销售创作台会话索引（永久轻量）';

CREATE TABLE IF NOT EXISTS `t_sales_recommend_batch` (
  `id` bigint NOT NULL COMMENT '批次ID',
  `session_id` bigint NOT NULL COMMENT '会话ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `persona` varchar(64) NOT NULL COMMENT '人设',
  `audience` varchar(64) NOT NULL COMMENT '受众',
  `product` varchar(64) NOT NULL COMMENT '产品/主题',
  `source` varchar(20) NOT NULL COMMENT 'initial|regenerate|cache',
  `from_cache` tinyint NOT NULL DEFAULT 0 COMMENT '是否来自 LLM 缓存',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_session_created` (`session_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='推荐文案批次';

CREATE TABLE IF NOT EXISTS `t_sales_script_item` (
  `id` bigint NOT NULL COMMENT '文案ID',
  `session_id` bigint NOT NULL COMMENT '会话ID',
  `batch_id` bigint DEFAULT NULL COMMENT '推荐批次ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `title` varchar(200) DEFAULT NULL COMMENT '标题',
  `content` mediumtext NOT NULL COMMENT '正文',
  `script_type` varchar(50) DEFAULT NULL COMMENT '类型',
  `architecture_name` varchar(100) DEFAULT NULL COMMENT 'Prompt 架构名',
  `origin` varchar(20) NOT NULL COMMENT 'recommend|inline|modified',
  `parent_item_id` bigint DEFAULT NULL COMMENT '改稿父文案',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_session_created` (`session_id`, `created_at`),
  KEY `idx_batch` (`batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='销售创作台文案条目';

CREATE TABLE IF NOT EXISTS `t_sales_creative_message` (
  `id` bigint NOT NULL COMMENT '消息ID',
  `session_id` bigint NOT NULL COMMENT '会话ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `seq` int NOT NULL COMMENT '会话内序号',
  `section` varchar(20) NOT NULL COMMENT 'recommendation|chat',
  `kind` varchar(30) NOT NULL COMMENT 'text|script|modified|script-inline',
  `role` varchar(20) NOT NULL COMMENT 'user|assistant',
  `content` mediumtext COMMENT '文本内容',
  `script_item_id` bigint DEFAULT NULL COMMENT '关联文案',
  `batch_id` bigint DEFAULT NULL COMMENT '关联推荐批次',
  `intent` varchar(30) DEFAULT NULL COMMENT 'consult|generate|modify|recommend',
  `meta_json` json DEFAULT NULL COMMENT '扩展元数据',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_session_seq` (`session_id`, `seq`),
  KEY `idx_session_section` (`session_id`, `section`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='销售创作台消息时间线';
