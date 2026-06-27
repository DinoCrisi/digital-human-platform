package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * <p>
 * AI点数消费流水表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_sys_point_transaction")
@Schema(name = "SysPointTransaction", description = "AI点数消费流水表")
public class SysPointTransaction implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "流水ID")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "用户ID")
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    private Long userId;

    @Schema(description = "类型: 1-充值(加), 2-消耗(减),3-失败返还(加)")
    @TableField("type")
    private Integer type;

    @Schema(description = "变动点数")
    @TableField("amount")
    private Integer amount;

    @Schema(description = "业务模块")
    @TableField("biz_type")
    private String bizType;

    @Schema(description = "关联的业务表ID")
    @TableField("biz_id")
    private Long bizId;

    @Schema(description = "备注说明")
    @TableField("remark")
    private String remark;

    @Schema(description = "发生时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
