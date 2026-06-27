package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.IdType;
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
 * 系统数据字典表
 * </p>
 *
 * @author codegen
 * @since 2026-05-22
 */
@Getter
@Setter
@ToString
@TableName("t_sys_dict")
@Schema(name = "SysDict", description = "系统数据字典表")
public class SysDict implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @Schema(description = "主键ID")
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 字典编码 (通常是英文，如: sys_user_status, gender)
     */
    @TableField("dict_code")
    @Schema(description = "字典编码 (通常是英文，如: sys_user_status, gender)")
    private String dictCode;

    /**
     * 字典名称 (通常是中文，如: 用户状态, 性别)
     */
    @TableField("dict_name")
    @Schema(description = "字典名称 (通常是中文，如: 用户状态, 性别)")
    private String dictName;

    /**
     * 字典项值 (允许为空，常用于表示\"全部\"或不限)
     */
    @TableField("item_value")
    @Schema(description = "字典项值 (允许为空，常用于表示\"全部\"或不限)")
    private String itemValue;

    /**
     * 字典项文本 (通常是展示用的中文，如: 正常, 禁用, 男, 女)
     */
    @TableField("item_text")
    @Schema(description = "字典项文本 (通常是展示用的中文，如: 正常, 禁用, 男, 女)")
    private String itemText;

    /**
     * 排序号 (用于控制展示顺序，越小越靠前)
     */
    @TableField("sort_order")
    @Schema(description = "排序号 (用于控制展示顺序，越小越靠前)")
    private Integer sortOrder;

    /**
     * 是否默认项 (0:否, 1:是)
     */
    @TableField("is_default")
    @Schema(description = "是否默认项 (0:否, 1:是)")
    private Boolean isDefault;

    /**
     * 状态 (0:禁用, 1:启用)
     */
    @TableField("status")
    @Schema(description = "状态 (0:禁用, 1:启用)")
    private Boolean status;

    /**
     * 描述/备注
     */
    @TableField("description")
    @Schema(description = "描述/备注")
    private String description;

    /**
     * 创建时间
     */
    @TableField("created_at")
    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField("updated_at")
    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;

    /**
     * 创建人
     */
    @TableField("create_by")
    @Schema(description = "创建人")
    private String createBy;

    /**
     * 更新人
     */
    @TableField("update_by")
    @Schema(description = "更新人")
    private String updateBy;

    /**
     * 逻辑删除标记 (0:未删除, 1:已删除)
     */
    @TableField("is_deleted")
    @Schema(description = "逻辑删除标记 (0:未删除, 1:已删除)")
    private Boolean isDeleted;
}
