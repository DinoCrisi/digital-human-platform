package com.lingying.digitalhuman.common.trace;

/**
 * 子步骤标识，用于日志 MDC（bizStep）。
 */
public enum BizStep {

    TRAINING,
    TRAINING_DONE_RESUME,
    DUIX_GEN,
    COMPENSATE,
    SSE_NOTIFY,

    SALES_ORCHESTRATE,
    SALES_BROLL,
    SALES_DH_SUBMIT,
    SALES_FFMPEG,

    DH_PIPELINE,
    VOICE_TRAINING,
    AUDIO_SYNTH,
    TEXT_GEN_IMAGE,

    /** 快速创作 v2：Register 消费者写入 Redis pending 上下文 */
    PENDING_REGISTER
}
