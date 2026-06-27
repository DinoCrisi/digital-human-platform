package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 视频生数字人传输对象
 *
 * @since: 2026/5/11
 */
@Data
@Schema(name = "VideoGenDHDto", description = "视频生成数字人请求参数模型")
public class VideoGenDHDto {

    @NotBlank(message = "训练视频URL不能为空")
    @Schema(description = "训练视频文件URL地址", example = "https://oss.example.com/videos/training_01.mp4", requiredMode = Schema.RequiredMode.REQUIRED)
    private String trainingVideoUrl;

    @Schema(description = "授权视频文件URL地址（合规性证明）", example = "https://oss.example.com/videos/licence_01.mp4")
    private String licenceVideoUrl;

    @NotBlank(message = "数字人模型名称不能为空")
    @Schema(description = "数字人模型名称", example = "虚拟主播-小王", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

//    @NotBlank(message = "数字人性别不能为空")
    @Schema(description = "数字人性别 0-不限, 1-男, 2-女", example = "1", allowableValues = {"0", "1", "2"})
    private String gender;

    @NotNull(message = "声音克隆开关未设置")
    @Schema(description = "声音克隆开关：0-不启用，1-启用", example = "1", allowableValues = {"0", "1"})
    private Integer voiceClone;
}