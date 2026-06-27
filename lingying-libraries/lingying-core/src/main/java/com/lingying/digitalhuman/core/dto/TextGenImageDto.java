package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 文生图
 *
 * @since: 2026/5/16
 */
@Data
@Schema(name = "TextGenImageDto", description = "文生图")
public class TextGenImageDto {

    /**
     * 形象描述
     **/
    @NotBlank(message = "形象描述未填写")
    @Schema(description = "形象描述")
    private String text;

    /**
     * 图片风格字典 ID 列表（dict_type=2，第一个为主风格）
     **/
    @NotEmpty(message = "图片风格未选择")
    @Schema(description = "图片风格ID列表（t_prompt_dict.id，dict_type=2，第一个为主风格）")
    private List<Long> imageStyleIds;

    /**
     * 生图模型 ID（来自 AI 模型列表接口，类型=1）
     **/
    @NotNull(message = "未选择生图模型")
    @Schema(description = "生图模型ID（t_ai_model.id）")
    private Long aiModelId;

    /**
     * 图片宽高比，如 1:1、16:9、9:16、4:3、3:4；默认 1:1
     **/
    @Schema(description = "图片宽高比（1:1、16:9、9:16、4:3、3:4），默认 1:1")
    private String aspectRatio;

}
