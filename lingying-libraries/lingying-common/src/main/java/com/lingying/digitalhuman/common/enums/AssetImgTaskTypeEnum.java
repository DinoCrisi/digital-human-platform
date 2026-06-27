package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 图片任务类型（t_asset_img.task_type）。
 */
@Getter
@RequiredArgsConstructor
public enum AssetImgTaskTypeEnum {

    TEXT_GEN("TEXT_GEN"),
    IMG_OPTIMIZE("IMG_OPTIMIZE");

    private final String code;

    public static AssetImgTaskTypeEnum fromCode(String code) {
        if (StrUtil.isBlank(code)) {
            return TEXT_GEN;
        }
        String normalized = code.trim().toUpperCase();
        for (AssetImgTaskTypeEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value;
            }
        }
        throw BusinessException.error("不支持的图片任务类型: " + code);
    }
}
