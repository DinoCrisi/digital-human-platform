package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.List;

/**
 * 按 ID 列表批量查询任务状态
 */
@Getter
@Setter
@Schema(name = "TaskStatusBatchQueryDto", description = "批量任务状态查询")
public class TaskStatusBatchQueryDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotEmpty(message = "ID列表不能为空")
    @Schema(description = "待查询的任务ID列表")
    private List<Long> ids;
}
