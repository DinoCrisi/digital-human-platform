package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 图片优化任务提交参数。
 */
@Data
@Schema(name = "OptimizeImageDto", description = "图片优化任务")
public class OptimizeImageDto {

    @NotBlank(message = "源图片地址不能为空")
    @Schema(description = "源图片 URL（需命中后端白名单）")
    private String sourceImgUrl;

    @NotBlank(message = "优化提示词不能为空")
    @Size(max = 500, message = "优化提示词长度不能超过500")
    @Schema(description = "优化提示词")
    private String optimizePrompt;

    @Schema(description = "输出尺寸，默认 1024x1536")
    private String size;

    @Schema(description = "输出质量，默认 high")
    private String quality;

    @Schema(description = "返回格式，默认 b64_json")
    private String responseFormat;
}
