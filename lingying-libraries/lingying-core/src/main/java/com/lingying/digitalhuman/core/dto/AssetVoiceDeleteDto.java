package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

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
@Schema(name = "AssetVoiceDeleteDto", description = "音色库表")
public class AssetVoiceDeleteDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 音色唯一标识
     */
    @NotNull(message = "音色ID不能为空")
    @Schema(description = "音色唯一标识")
    @TableId(value = "id")
    private Long id;

}
