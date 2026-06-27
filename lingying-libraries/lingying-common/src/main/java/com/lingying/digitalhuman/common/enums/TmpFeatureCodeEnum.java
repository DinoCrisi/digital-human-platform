package com.lingying.digitalhuman.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 临时功能试用次数限制：feature_code 枚举
 * code 用于存库 t_tmp_user_feature_limit.feature_code
 * label 作为中文说明返回给前端展示/配置
 */
@Getter
@AllArgsConstructor
public enum TmpFeatureCodeEnum {
    VIDEO_GEN_DH("VIDEO_GEN_DH", "视频生数字人"),
    TEXT_GEN_DH("TEXT_GEN_DH", "文生数字人"),
    IMG_GEN_DH("IMG_GEN_DH", "图生数字人"),

    TEXT_GEN_IMAGE("TEXT_GEN_IMAGE", "文生图"),
    IMG_OPTIMIZE("IMG_OPTIMIZE", "图片AI优化"),
    COPYWRITING("COPYWRITING", "文案创作（响应式SSE）"),
    EXTRACT_VIDEO_COPY("EXTRACT_VIDEO_COPY", "提取视频文案（响应式SSE）"),
    COMPOSE_VIDEO("COMPOSE_VIDEO", "销售创作台"),

    GEN_VIDEO_NORMAL("GEN_VIDEO_NORMAL", "常规视频创作"),
    GEN_VIDEO_FAST("GEN_VIDEO_FAST", "快速视频创作");

    // 注解参数需要编译期常量；给 Controller 侧提供 *_CODE 常量
    public static final String VIDEO_GEN_DH_CODE = "VIDEO_GEN_DH";
    public static final String TEXT_GEN_DH_CODE = "TEXT_GEN_DH";
    public static final String IMG_GEN_DH_CODE = "IMG_GEN_DH";

    public static final String TEXT_GEN_IMAGE_CODE = "TEXT_GEN_IMAGE";
    public static final String IMG_OPTIMIZE_CODE = "IMG_OPTIMIZE";
    public static final String COPYWRITING_CODE = "COPYWRITING";
    public static final String EXTRACT_VIDEO_COPY_CODE = "EXTRACT_VIDEO_COPY";
    public static final String COMPOSE_VIDEO_CODE = "COMPOSE_VIDEO";

    public static final String GEN_VIDEO_NORMAL_CODE = "GEN_VIDEO_NORMAL";
    public static final String GEN_VIDEO_FAST_CODE = "GEN_VIDEO_FAST";

    private final String code;
    private final String label;

    public static TmpFeatureCodeEnum fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("featureCode 不能为空");
        }
        for (TmpFeatureCodeEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的 featureCode: " + code);
    }
}

