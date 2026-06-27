package com.lingying.digitalhuman.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 训练视频列表排序（video/list 接口 orderBy）
 */
@Getter
@RequiredArgsConstructor
public enum AssetTrainingVideoOrderByEnum {

    LATEST_UPDATE(1, "最近更新"),
    EARLIEST_UPDATE(2, "最早更新"),
    NAME_ASC(3, "名称排序"),
    ;

    private final int code;
    private final String label;

    public static AssetTrainingVideoOrderByEnum fromCode(Integer code) {
        if (code == null) {
            return LATEST_UPDATE;
        }
        for (AssetTrainingVideoOrderByEnum value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的排序方式，可选：1-最近更新 2-最早更新 3-名称排序");
    }
}
