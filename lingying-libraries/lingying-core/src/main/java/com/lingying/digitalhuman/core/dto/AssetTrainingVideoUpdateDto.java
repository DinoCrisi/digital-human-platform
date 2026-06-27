package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * <p>
 * 训练视频素材库表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_asset_training_video")
@Schema(name = "AssetTrainingVideoUpdateDto", description = "训练视频编辑（当前支持名称）")
public class AssetTrainingVideoUpdateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "id不能为空")
    @Schema(description = "视频唯一标识")
    private Long id;

    @NotBlank(message = "训练视频名称不能为空")
    @Schema(description = "训练视频名称")
    private String name;

}
