package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * <p>
 * 异步生成任务队列表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_sys_task_queue")
@Schema(name = "SysTaskQueue", description = "异步生成任务队列表")
public class SysTaskQueue implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "任务ID")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "发起用户ID")
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    private Long userId;

    @Schema(description = "任务类型(train_dh, gen_video, txt_to_img)")
    @TableField("task_type")
    private String taskType;

    @Schema(description = "关联业务ID")
    @TableField("biz_id")
    private Long bizId;

    @Schema(description = "0-排队中, 1-处理中, 2-成功, 3-失败")
    @TableField("status")
    private Integer status;

    @Schema(description = "该任务预扣的点数")
    @TableField("cost_points")
    private Integer costPoints;

    @Schema(description = "重试次数(防MQ死循环)")
    @TableField("retry_count")
    private Integer retryCount;

    @Schema(description = "点数扣除 0 已预扣 1 已确认消耗 2 已返还（防集群重复返还）")
    @TableField("point_settled")
    private Integer pointSettled;

    @Schema(description = "资源类型：TRIAL_COUNT / REAL_POINTS")
    @TableField("resource_type")
    private String resourceType;

    @Schema(description = "试用次数 feature_code")
    @TableField("feature_code")
    private String featureCode;

    @Schema(description = "失败原因日志")
    @TableField("error_msg")
    private String errorMsg;

    @Schema(description = "任务提交时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "状态更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
