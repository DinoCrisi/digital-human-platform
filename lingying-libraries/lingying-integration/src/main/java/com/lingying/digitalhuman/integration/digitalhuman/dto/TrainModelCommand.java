package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 训练数字人模型命令（厂商无关）。
 */
@Data
@Builder
public class TrainModelCommand {

    /** 训练用视频可访问 URL */
    private String videoUrl;

    /** 模型展示名称 */
    private String modelName;
}
