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
 * 【临时表】用户功能使用次数限制表
 * </p>
 *
 * @author codegen
 * @since 2026-05-27
 */
@Getter
@Setter
@ToString
@TableName("t_tmp_user_feature_limit")
@Schema(name = "TmpUserFeatureLimit", description = "【临时表】用户功能使用次数限制表")
public class TmpUserFeatureLimit implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @Schema(description = "主键ID")
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 用户ID
     */
    @TableField("user_id")
    @Schema(description = "用户ID")
    private Long userId;

    /**
     * 功能标识，例如: DIGITAL_HUMAN(数字人), VIDEO_CREATE(视频创作)
     */
    @TableField("feature_code")
    @Schema(description = "功能标识，例如: DIGITAL_HUMAN(数字人), VIDEO_CREATE(视频创作)")
    private String featureCode;

    /**
     * 已使用次数
     */
    @TableField("used_count")
    @Schema(description = "已使用次数")
    private Integer usedCount;

    /**
     * 最大限制次数（便于后续临时调整）
     */
    @TableField("max_limit")
    @Schema(description = "最大限制次数（便于后续临时调整）")
    private Integer maxLimit;

    /**
     * 创建时间
     */
    @TableField("create_time")
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField("update_time")
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
