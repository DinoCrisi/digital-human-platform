-- 仅用于「已有旧版 t_asset_img、且尚无 task_type/source_img_url/error_msg 列」的环境。
-- 新环境请只执行 t_asset_img_create_table.sql（已含优化字段），勿再执行本 ALTER。
-- t_asset_img 增加图片优化任务字段（兼容文生图）
ALTER TABLE `t_asset_img`
    ADD COLUMN `task_type` varchar(32) NULL DEFAULT 'TEXT_GEN' COMMENT '任务类型：TEXT_GEN/IMG_OPTIMIZE' AFTER `ai_provider_code`,
    ADD COLUMN `source_img_url` varchar(1024) NULL COMMENT '图片优化源图 URL' AFTER `task_type`,
    ADD COLUMN `error_msg` varchar(1024) NULL COMMENT '失败原因' AFTER `source_img_url`;

UPDATE `t_asset_img`
SET `task_type` = 'TEXT_GEN'
WHERE `task_type` IS NULL OR `task_type` = '';
