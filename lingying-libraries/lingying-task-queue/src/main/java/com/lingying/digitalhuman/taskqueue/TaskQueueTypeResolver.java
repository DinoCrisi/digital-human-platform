package com.lingying.digitalhuman.taskqueue;

import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.DigitalHumanGenTypeConstants;

import java.util.Objects;

/**
 * 业务实体类型 → 任务队列 task_type 映射工具类。
 * <p>
 * 将视频项目创建类型、数字人生成类型等业务枚举转换为任务队列内部的任务类型常量。
 * </p>
 */
public final class TaskQueueTypeResolver {

    private TaskQueueTypeResolver() {
    }

    /**
     * 根据视频项目创建类型解析对应的任务类型。
     *
     * @param createType 视频项目创建类型（VideoProjectCreateType）
     * @return 任务类型常量
     */
    public static String resolveVideoProjectTaskType(Integer createType) {
        if (Objects.equals(createType, VideoProjectCreateType.FAST)) {
            return TaskQueueTypes.GEN_VIDEO_FAST;
        }
        if (Objects.equals(createType, VideoProjectCreateType.SALES_CREATIVE)) {
            return TaskQueueTypes.COMPOSE_VIDEO;
        }
        return TaskQueueTypes.GEN_VIDEO_NORMAL;
    }

    /**
     * 根据数字人生成类型解析对应的任务类型。
     *
     * @param genType 数字人生成类型（DigitalHumanGenTypeConstants）
     * @return 任务类型常量
     */
    public static String resolveDigitalHumanTaskType(Integer genType) {
        if (Objects.equals(genType, DigitalHumanGenTypeConstants.VIDEO_GEN)) {
            return TaskQueueTypes.VIDEO_GEN_DH;
        }
        if (Objects.equals(genType, DigitalHumanGenTypeConstants.IMAGE_GEN)) {
            return TaskQueueTypes.IMG_GEN_DH;
        }
        if (Objects.equals(genType, DigitalHumanGenTypeConstants.TEXT_GEN)) {
            return TaskQueueTypes.TEXT_GEN_DH;
        }
        return TaskQueueTypes.VIDEO_GEN_DH;
    }
}
