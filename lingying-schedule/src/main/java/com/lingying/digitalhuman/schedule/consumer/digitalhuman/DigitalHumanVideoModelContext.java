package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import lombok.Builder;
import lombok.Value;

/**
 * 由 {@code video_model_id} 解析出的图生视频调用参数。
 */
@Value
@Builder
public class DigitalHumanVideoModelContext {

    Long videoModelId;
    String modelCode;
    String aiProviderCode;
}
