package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 提示词字典
 */
@Getter
@Setter
@ToString
@TableName("t_prompt_dict")
@Schema(name = "PromptDict", description = "提示词字典")
public class PromptDict implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId("id")
    @Schema(description = "主键ID")
    private Long id;

    @TableField("dict_name")
    @Schema(description = "字典名")
    private String dictName;

    @TableField("prompt_value")
    @Schema(description = "提示词文本")
    private String promptValue;

    @TableLogic
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    @Schema(description = "软删除标记")
    private Integer isDeleted;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @TableField("order_id")
    @Schema(description = "排序编号，小在前")
    private Integer orderId;

    @TableField("dict_type")
    @Schema(description = "类型：1-情感基调 2-图片风格 3-语调 4-行业 5-场景 6-语气风格")
    private Integer dictType;

    public String getPromptValue() {
        return promptValue == null ? "" : promptValue;
    }
}
