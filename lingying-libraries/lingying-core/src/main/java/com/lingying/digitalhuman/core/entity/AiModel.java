package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * AI模型配置
 * </p>
 *
 * @author codegen
 * @since 2026-05-18
 */
@Getter
@Setter
@ToString
@TableName("t_ai_model")
@Schema(name = "AiModel", description = "AI模型配置")
public class AiModel implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId("id")
    @Schema(description = "主键ID")
    private Long id;

    /**
     * 模型名
     */
    @TableField("model_name")
    @Schema(description = "模型名")
    private String modelName;

    /**
     * 模型对应的code
     */
    @TableField("model_code")
    @Schema(description = "模型对应的code")
    private String modelCode;

    /**
     * AI 厂商编码，如 volc-ark
     */
    @TableField("provider_code")
    @Schema(description = "AI厂商编码")
    private String providerCode;

    /**
     * 模型描述
     */
    @TableField("remark")
    @Schema(description = "模型描述")
    private String remark;

    /**
     * 模型类型 1 图片模型 2 视频模型
     */
    @TableField("model_type")
    @Schema(description = "模型类型 1 图片模型 2 视频模型")
    private Integer modelType;

    /**
     * 软删除标记
     */
    @TableLogic
    @TableField(value = "is_deleted", fill =  FieldFill.INSERT)
    @Schema(description = "软删除标记")
    private Integer isDeleted;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
}
