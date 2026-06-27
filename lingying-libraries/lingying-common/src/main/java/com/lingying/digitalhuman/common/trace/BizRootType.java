package com.lingying.digitalhuman.common.trace;

/**
 * 大业务根类型，用于日志 MDC 关联（bizRootType）。
 */
public enum BizRootType {

    /** 快速创作 v2（根 ID 为 projectId） */
    FAST_VIDEO_V2,

    /** 常规/快速 v1 视频作品（根 ID 为 projectId） */
    VIDEO_PROJECT,

    /** 销售创作台（根 ID 为 projectId） */
    SALES_CREATIVE,

    /** 独立训练视频（无大业务根，仅 bizEntityId） */
    TRAINING_VIDEO,

    /** 数字人资产生成（根 ID 为 digitalHumanId） */
    DIGITAL_HUMAN,

    /** 音色资产（根 ID 为 voiceId） */
    VOICE_ASSET,

    /** 音频合成任务（根 ID 为 synthesis taskId） */
    AUDIO_SYNTHESIS,

    /** 文生图任务（根 ID 为 imgTaskId） */
    TEXT_GEN_IMAGE
}
