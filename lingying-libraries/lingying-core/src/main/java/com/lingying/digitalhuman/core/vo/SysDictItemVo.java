package com.lingying.digitalhuman.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 系统字典项（下拉选项）
 */
@Data
@Schema(description = "系统字典项")
public class SysDictItemVo {

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "字典编码")
    private String dictCode;

    @Schema(description = "字典名称")
    private String dictName;

    @Schema(description = "字典项值")
    private String itemValue;

    @Schema(description = "字典项展示文本")
    private String itemText;

    @Schema(description = "排序号，越小越靠前")
    private Integer sortOrder;

    @Schema(description = "是否默认项")
    private Boolean isDefault;
}
