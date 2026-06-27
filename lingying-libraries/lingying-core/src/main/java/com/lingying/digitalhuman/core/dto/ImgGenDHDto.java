package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.util.List;

/**
 * 图生数字人（用户上传真人照片）
 */
@Getter
@Setter
@ToString
@Schema(name = "ImgGenDHDto", description = "图生数字人")
public class ImgGenDHDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "数字人名称不能为空")
    @Schema(description = "数字人名称")
    private String name;

    @NotNull(message = "图生视频模型ID不能为空")
    @Schema(description = "图生视频模型ID（t_ai_model.id，类型=2）")
    private Long videoModelId;

    @NotBlank(message = "正脸照片不能为空")
    @Schema(description = "正脸照片 URL（公网可访问）")
    private String frontalPhoto;

    @Schema(description = "其他角度照片 URL 列表（可选）")
    private List<String> otherPhotos;

    @Schema(description = "授权视频 URL（预留，当前可不传）")
    private String licencesVideo;

    @Schema(description = "图生视频画面/表演描述（可选，优先作为主描述；系统会在其后拼接完整质量基线：口播风格、镜头、画质、无字幕、跟图一致等）")
    private String videoPrompt;

    @Schema(description = "图生视频口播正文（可选，不传则使用系统默认口播）")
    private String videoSpokenScript;
}
