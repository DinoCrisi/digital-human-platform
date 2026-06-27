package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import static com.lingying.digitalhuman.common.constants.CopywritingConstants.MAX_GENERATE_COUNT;
import static com.lingying.digitalhuman.common.constants.CopywritingConstants.MIN_GENERATE_COUNT;

/**
 * 文案创作请求
 */
@Data
@Schema(name = "AICopywritingCreationDto", description = "文案创作请求")
public class AICopywritingCreationDto {

    /**
     * 类型：1-AI文案创作 2-爆款文案仿写（type=2 时 toneStyle、originTxt 必填）
     **/
    @NotNull(message = "文案创作类型不能为空")
    @Schema(description = "类型 1 AI文案创作 2 爆款文案仿写", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer type;

    /**
     * 行业（t_prompt_dict）
     **/
    @NotNull(message = "未选择行业")
    @Schema(description = "行业 字典ID")
    private Long industryId;

    /**
     * 场景（t_prompt_dict）
     **/
    @NotNull(message = "未选择场景")
    @Schema(description = "场景 字典ID")
    private Long sceneId;

    /**
     * 语气风格（t_prompt_dict） type = 2 必填
     **/
    @Schema(description = "语气风格 字典ID type = 2 必填")
    private Long toneStyle;

    /**
     * 原始文案参考
     **/
    @Schema(description = "原始文案参考 type = 2 必填")
    private String originTxt;

    /**
     * 视频想法
     **/
    @NotBlank(message = "视频想法未填写")
    @Schema(description = "视频想法")
    private String videoIdea;

    /**
     * 生成条数（AI 按约定分隔符输出多条方案，后端拆分后通过 SSE 推送）
     **/
    @NotNull(message = "生成条数不能为空")
    @Min(value = MIN_GENERATE_COUNT, message = "生成条数至少为 1")
    @Max(value = MAX_GENERATE_COUNT, message = "生成条数最多为 10")
    @Schema(description = "生成条数", example = "3")
    private Integer num;
}
