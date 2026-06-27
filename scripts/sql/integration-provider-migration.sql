-- =============================================================================
-- 第三方集成厂商字段迁移（MySQL）
-- 厂商编码（与 Java 枚举一致）：
--   AI 域：volc-ark（火山方舟）
--   数字人域：duix
--
-- 使用说明：
--   1. 执行前请备份数据库
--   2. 建议按 Part 1 → Part 2 → Part 3 顺序执行
--   3. Part 1 的 ALTER 仅可执行一次；若列已存在会报错，可跳过对应语句
-- =============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- =============================================================================
-- Part 1：字段添加（DDL）
-- =============================================================================

-- t_ai_model：模型配置绑定 AI 厂商
ALTER TABLE t_ai_model
    ADD COLUMN provider_code VARCHAR(32) NOT NULL DEFAULT 'volc-ark'
        COMMENT 'AI厂商编码: volc-ark=火山方舟'
        AFTER model_code;

-- t_asset_img：文生图任务
ALTER TABLE t_asset_img
    ADD COLUMN ai_provider_code VARCHAR(32) NOT NULL DEFAULT 'volc-ark'
        COMMENT '文生图AI厂商: volc-ark'
        AFTER status;

-- t_video_project：口播视频合成
ALTER TABLE t_video_project
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix'
        COMMENT '口播视频数字人厂商: duix'
        AFTER thirdparty_task_id;

-- t_asset_training_video：训练视频
ALTER TABLE t_asset_training_video
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix'
        COMMENT '训练视频数字人厂商: duix'
        AFTER thirdparty_id;

-- t_asset_voice：音色
ALTER TABLE t_asset_voice
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix'
        COMMENT '音色训练数字人厂商: duix'
        AFTER thirdparty_id;

-- t_audio_synthesis：音频合成
ALTER TABLE t_audio_synthesis
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix'
        COMMENT '音频合成数字人厂商: duix'
        AFTER status;

-- t_asset_digital_human：数字人（复合流水线：AI + 数字人双字段）
ALTER TABLE t_asset_digital_human
    ADD COLUMN ai_provider_code VARCHAR(32) NULL DEFAULT NULL
        COMMENT '图生视频AI厂商(gen_type=2/3): volc-ark; gen_type=1 可为空'
        AFTER gen_type,
    ADD COLUMN dh_provider_code VARCHAR(32) NOT NULL DEFAULT 'duix'
        COMMENT '数字人训练/合成厂商: duix'
        AFTER ai_provider_code;

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
-- Part 2：厂商主数据（可选字典表，便于后台展示与扩展）
-- 若不需要字典表可跳过本段
-- =============================================================================

CREATE TABLE IF NOT EXISTS t_integration_provider (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    provider_code VARCHAR(32)  NOT NULL COMMENT '厂商编码',
    provider_name VARCHAR(64)  NOT NULL COMMENT '厂商名称',
    domain_type   VARCHAR(16)  NOT NULL COMMENT '能力域: ai | digital_human',
    enabled       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    sort_order    INT          NOT NULL DEFAULT 0 COMMENT '排序',
    remark        VARCHAR(255) NULL COMMENT '备注',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_provider_code (provider_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='第三方集成厂商字典';

-- 插入当前仅有的两种厂商（重复执行使用 IGNORE）
INSERT IGNORE INTO t_integration_provider (provider_code, provider_name, domain_type, sort_order, remark)
VALUES
    ('volc-ark', '火山方舟', 'ai', 10, '对话/文生图/图生视频'),
    ('duix',     'Duix',     'digital_human', 10, '音色训练/模型训练/口播视频/音频合成');

-- =============================================================================
-- Part 3：业务表历史数据回填（UPDATE）
-- 将已有记录统一写入默认厂商；新数据由应用层在提交任务时写入
-- =============================================================================

-- AI 模型：全部为火山
UPDATE t_ai_model
SET provider_code = 'volc-ark'
WHERE provider_code IS NULL
   OR provider_code = ''
   OR provider_code NOT IN ('volc-ark');

-- 文生图任务
UPDATE t_asset_img
SET ai_provider_code = 'volc-ark'
WHERE ai_provider_code IS NULL
   OR ai_provider_code = ''
   OR ai_provider_code NOT IN ('volc-ark');

-- 视频作品
UPDATE t_video_project
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL
   OR dh_provider_code = ''
   OR dh_provider_code NOT IN ('duix');

-- 训练视频
UPDATE t_asset_training_video
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL
   OR dh_provider_code = ''
   OR dh_provider_code NOT IN ('duix');

-- 音色
UPDATE t_asset_voice
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL
   OR dh_provider_code = ''
   OR dh_provider_code NOT IN ('duix');

-- 音频合成
UPDATE t_audio_synthesis
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL
   OR dh_provider_code = ''
   OR dh_provider_code NOT IN ('duix');

-- 数字人：数字人域一律 duix
UPDATE t_asset_digital_human
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL
   OR dh_provider_code = ''
   OR dh_provider_code NOT IN ('duix');

-- 数字人：文生/图生流水线需要火山图生视频（gen_type 2=图生 3=文生）
UPDATE t_asset_digital_human
SET ai_provider_code = 'volc-ark'
WHERE gen_type IN (2, 3)
  AND (ai_provider_code IS NULL OR ai_provider_code = '' OR ai_provider_code NOT IN ('volc-ark'));

-- 数字人：纯视频上传生成（gen_type 1）不使用 AI 域，保持 NULL
UPDATE t_asset_digital_human
SET ai_provider_code = NULL
WHERE gen_type = 1;

-- =============================================================================
-- Part 4：校验（执行后人工查看结果）
-- =============================================================================

-- SELECT provider_code, COUNT(*) FROM t_ai_model GROUP BY provider_code;
-- SELECT ai_provider_code, COUNT(*) FROM t_asset_img GROUP BY ai_provider_code;
-- SELECT dh_provider_code, COUNT(*) FROM t_video_project GROUP BY dh_provider_code;
-- SELECT dh_provider_code, COUNT(*) FROM t_asset_training_video GROUP BY dh_provider_code;
-- SELECT dh_provider_code, COUNT(*) FROM t_asset_voice GROUP BY dh_provider_code;
-- SELECT dh_provider_code, COUNT(*) FROM t_audio_synthesis GROUP BY dh_provider_code;
-- SELECT gen_type, ai_provider_code, dh_provider_code, COUNT(*) FROM t_asset_digital_human GROUP BY gen_type, ai_provider_code, dh_provider_code;
-- SELECT * FROM t_integration_provider ORDER BY domain_type, sort_order;
