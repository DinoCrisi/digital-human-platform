package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

/**
 * 文字生数字人
 */
@Getter
@Setter
@ToString
@Schema(name = "TextGenDHDto", description = "文字生数字人")
public class TextGenDHDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "数字人名称不能为空")
    @Schema(description = "数字人名称")
    private String name;

    @NotNull(message = "图生视频模型ID不能为空")
    @Schema(description = "图生视频模型ID（t_ai_model.id，类型=2）")
    private Long videoModelId;

    @NotBlank(message = "AI人像图片不能为空")
    @Schema(description = "AI生成的人像图片 URL")
    private String humanImg;

    @Schema(description = "图生视频画面/表演描述（可选，优先作为主描述；系统会在其后拼接完整质量基线；口播由默认或 videoSpokenScript 提供）")
    private String videoPrompt;

    @Schema(description = "图生视频口播正文（可选，不传则使用系统默认口播）")
    private String videoSpokenScript;
}
