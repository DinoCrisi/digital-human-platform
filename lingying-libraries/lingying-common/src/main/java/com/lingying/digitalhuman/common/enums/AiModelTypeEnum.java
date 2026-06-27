package com.lingying.digitalhuman.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * AI 模型类型（对应 t_ai_model.model_type）
 */
@Getter
@RequiredArgsConstructor
public enum AiModelTypeEnum {

    IMAGE(1, "图片模型"),
    VIDEO(2, "视频模型"),
    ;

    private final int code;
    private final String label;

    public static AiModelTypeEnum fromCode(Integer code) {
        if (code == null) {
            throw new IllegalArgumentException("模型类型不能为空");
        }
        for (AiModelTypeEnum value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的模型类型: " + code);
    }
}
