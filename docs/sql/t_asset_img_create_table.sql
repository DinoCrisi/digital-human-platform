-- 新环境建表脚本（已含图片优化字段）。已有旧表且无 optimize 列时，改跑 2026-06-17_t_asset_img_optimize_columns.sql。
CREATE TABLE IF NOT EXISTS `t_asset_img` (
    `id` bigint NOT NULL COMMENT '主键ID',
    `img_url` varchar(1024) DEFAULT NULL COMMENT '生成的图片URL',
    `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态 0 生成中 1 生成成功 2 生成失败',
    `ai_provider_code` varchar(64) DEFAULT NULL COMMENT '文生图 AI 厂商编码',
    `task_type` varchar(32) DEFAULT 'TEXT_GEN' COMMENT '任务类型：TEXT_GEN/IMG_OPTIMIZE',
    `source_img_url` varchar(1024) DEFAULT NULL COMMENT '图片优化源图 URL',
    `error_msg` varchar(1024) DEFAULT NULL COMMENT '失败原因',
    `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删除标记',
    `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='图片生成任务表';
