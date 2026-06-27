package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * 用户表（临时使用）
 * </p>
 *
 * @author codegen
 * @since 2026-05-21
 */
@Getter
@Setter
@ToString
@TableName("t_sys_user")
@Schema(name = "SysUser", description = "用户表（临时使用）")
public class SysUser implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户ID
     */
    @TableId("id")
    @Schema(description = "用户ID")
    private Long id;

    /**
     * 用户code（用于临时登录）
     */
    @TableField("user_code")
    @Schema(description = "用户code（用于临时登录）")
    private String userCode;

    /**
     * 点数
     */
    @TableField("point")
    @Schema(description = "点数")
    private Long point;

    /**
     * 乐观锁版本号
     */
    @TableField("point_version")
    @Schema(description = "乐观锁版本号")
    private Long pointVersion;

    /**
     * 用户说明
     */
    @TableField("remark")
    @Schema(description = "用户说明")
    private String remark;

    /**
     * 软删除标记
     */
    @TableField("is_deleted")
    @Schema(description = "软删除标记")
    private Byte isDeleted;

    /**
     * 创建时间
     */
    @TableField("create_at")
    @Schema(description = "创建时间")
    private LocalDateTime createAt;
}
