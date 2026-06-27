package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.*;
import com.lingying.digitalhuman.core.base.BasePageDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * 音色库表
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Getter
@Setter
@ToString
@TableName("t_asset_voice")
@Schema(name = "AssetVoiceQueryDto", description = "音色库表")
public class AssetVoiceQueryDto extends BasePageDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 音色名称
     */
    @TableField("name")
    @Schema(description = "音色名称")
    private String name;

    /**
     * 是否公共音色: 0-否, 1-是
     */
    @TableField("is_public")
    @Schema(description = "是否公共音色: 0-否, 1-是")
    private Integer isPublic;

    /**
     * 音色绑定状态 1 全部 2 可绑定 3 不可绑定
     */
    @Schema(description = "音色绑定状态 1 全部 2 可绑定 3 不可绑定")
    private Integer bindStatus;

    @Schema(description = "用户ID", hidden = true)
    private Long userId;
}
