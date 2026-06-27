-- =============================================================================
-- 仅数据回填 / 厂商主数据插入（列已添加后单独执行）
-- MySQL · 厂商：volc-ark（火山）、duix
-- =============================================================================

SET NAMES utf8mb4;

-- -----------------------------------------------------------------------------
-- 1. 厂商字典（可选）
-- -----------------------------------------------------------------------------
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

INSERT IGNORE INTO t_integration_provider (provider_code, provider_name, domain_type, sort_order, remark)
VALUES
    ('volc-ark', '火山方舟', 'ai', 10, '对话/文生图/图生视频'),
    ('duix',     'Duix',     'digital_human', 10, '音色训练/模型训练/口播视频/音频合成');

-- -----------------------------------------------------------------------------
-- 2. 各业务表默认厂商回填
-- -----------------------------------------------------------------------------

UPDATE t_ai_model
SET provider_code = 'volc-ark'
WHERE provider_code IS NULL OR provider_code = '' OR provider_code <> 'volc-ark';

UPDATE t_asset_img
SET ai_provider_code = 'volc-ark'
WHERE ai_provider_code IS NULL OR ai_provider_code = '' OR ai_provider_code <> 'volc-ark';

UPDATE t_video_project
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL OR dh_provider_code = '' OR dh_provider_code <> 'duix';

UPDATE t_asset_training_video
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL OR dh_provider_code = '' OR dh_provider_code <> 'duix';

UPDATE t_asset_voice
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL OR dh_provider_code = '' OR dh_provider_code <> 'duix';

UPDATE t_audio_synthesis
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL OR dh_provider_code = '' OR dh_provider_code <> 'duix';

UPDATE t_asset_digital_human
SET dh_provider_code = 'duix'
WHERE dh_provider_code IS NULL OR dh_provider_code = '' OR dh_provider_code <> 'duix';

UPDATE t_asset_digital_human
SET ai_provider_code = 'volc-ark'
WHERE gen_type IN (2, 3)
  AND (ai_provider_code IS NULL OR ai_provider_code = '' OR ai_provider_code <> 'volc-ark');

UPDATE t_asset_digital_human
SET ai_provider_code = NULL
WHERE gen_type = 1;
