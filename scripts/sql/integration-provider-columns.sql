-- 已合并至 integration-provider-migration.sql（完整 DDL + 数据回填）
-- 本文件保留精简版，便于快速执行

-- 第三方集成厂商：按任务/配置落库，支持动态切换与补偿回查
-- 执行前请备份；历史数据按默认值回填
-- 厂商：volc-ark=火山方舟，duix=Duix数字人

ALTER TABLE t_ai_model
    ADD COLUMN provider_code VARCHAR(32) NOT NULL DEFAULT 'volc-ark' COMMENT 'AI厂商: volc-ark' AFTER model_code;

ALTER TABLE t_asset_img
    ADD COLUMN ai_provider_code VARCHAR(32) NOT NULL DEFAULT 'volc-ark' COMMENT '文生图AI厂商' AFTER status;

ALTER TABLE t_video_project
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix' COMMENT '口播视频合成数字人厂商' AFTER thirdparty_task_id;

ALTER TABLE t_asset_training_video
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix' COMMENT '训练视频数字人厂商' AFTER thirdparty_id;

ALTER TABLE t_asset_voice
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix' COMMENT '音色训练数字人厂商' AFTER thirdparty_id;

ALTER TABLE t_audio_synthesis
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix' COMMENT '音频合成数字人厂商' AFTER status;

ALTER TABLE t_asset_digital_human
    ADD COLUMN ai_provider_code VARCHAR(32) NULL DEFAULT NULL COMMENT '图生视频AI厂商(gen_type 2/3)' AFTER gen_type,
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix' COMMENT '数字人训练/合成厂商' AFTER ai_provider_code;

UPDATE t_ai_model SET provider_code = 'volc-ark' WHERE provider_code IS NULL OR provider_code = '';
UPDATE t_asset_img SET ai_provider_code = 'volc-ark' WHERE ai_provider_code IS NULL OR ai_provider_code = '';
UPDATE t_video_project SET dh_provider_code = 'duix' WHERE dh_provider_code IS NULL OR dh_provider_code = '';
UPDATE t_asset_training_video SET dh_provider_code = 'duix' WHERE dh_provider_code IS NULL OR dh_provider_code = '';
UPDATE t_asset_voice SET dh_provider_code = 'duix' WHERE dh_provider_code IS NULL OR dh_provider_code = '';
UPDATE t_audio_synthesis SET dh_provider_code = 'duix' WHERE dh_provider_code IS NULL OR dh_provider_code = '';
UPDATE t_asset_digital_human SET dh_provider_code = 'duix' WHERE dh_provider_code IS NULL OR dh_provider_code = '';
UPDATE t_asset_digital_human SET ai_provider_code = 'volc-ark'
WHERE gen_type IN (2, 3) AND (ai_provider_code IS NULL OR ai_provider_code = '');
