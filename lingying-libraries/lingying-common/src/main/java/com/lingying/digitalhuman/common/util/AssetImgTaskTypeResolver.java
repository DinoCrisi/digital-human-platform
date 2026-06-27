package com.lingying.digitalhuman.common.util;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.enums.AssetImgTaskTypeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;

/**
 * 图片任务类型解析：DB 记录为准，MQ payload 仅作兼容回退。
 */
public final class AssetImgTaskTypeResolver {

    private AssetImgTaskTypeResolver() {
    }

    public static AssetImgTaskTypeEnum resolve(String dbTaskType, String payloadTaskType) {
        if (StrUtil.isNotBlank(dbTaskType)) {
            AssetImgTaskTypeEnum dbType = AssetImgTaskTypeEnum.fromCode(dbTaskType);
            if (StrUtil.isNotBlank(payloadTaskType)
                    && !dbType.getCode().equalsIgnoreCase(payloadTaskType.trim())) {
                throw BusinessException.error("任务数据异常");
            }
            return dbType;
        }
        return AssetImgTaskTypeEnum.fromCode(payloadTaskType);
    }
}
