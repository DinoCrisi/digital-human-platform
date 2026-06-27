package com.lingying.digitalhuman.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 提示词字典类型（t_prompt_dict.dict_type）
 */
@Getter
@RequiredArgsConstructor
public enum PromptDictTypeEnum {

    EMOTIONAL_TONE(1, "情感基调"),
    IMAGE_STYLE(2, "图片风格"),
    VOICE_TONE(3, "语调"),
    INDUSTRY(4, "行业"),
    VIDEO_SCENE(5, "场景"),
    TONE_STYLE(6, "语气风格"),
    ;

    private final int code;
    private final String label;

    public static PromptDictTypeEnum fromCode(Integer code) {
        if (code == null) {
            throw new IllegalArgumentException("字典类型不能为空");
        }
        for (PromptDictTypeEnum value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的字典类型: " + code);
    }
}
