package com.lingying.digitalhuman.integration.utils;

/**
 * 人物参考图景别（用于图生视频提示词）。
 */
public enum ReferenceImageFraming {

    /** 全身照：头顶至脚底（或接近脚底）均在画面内 */
    FULL_BODY,

    /** 半身照：通常为腰部/胸部以上 */
    HALF_BODY,

    /** 肩部以上近景/大头 */
    HEADSHOT,

    /** 无法识别时：提示词要求严格跟随参考图，不指定全身或半身 */
    MATCH_REFERENCE;

    /**
     * 图生视频画面描述中的景别短语（拼入 {@code DoubaoProperties} 默认视觉提示词）。
     */
    public String visualFramingClause() {
        return switch (this) {
            case FULL_BODY -> "全身完整出镜，从头到脚均在画面内";
            case HALF_BODY -> "半身近景，腰部或胸部以上构图";
            case HEADSHOT -> "肩部以上近景";
            case MATCH_REFERENCE -> "画面构图与景别与参考图严格一致";
        };
    }
}
