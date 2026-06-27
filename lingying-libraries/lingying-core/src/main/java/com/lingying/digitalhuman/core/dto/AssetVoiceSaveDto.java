package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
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
@Schema(name = "AssetVoiceSaveDto", description = "音色库表")
public class AssetVoiceSaveDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 音色名称
     */
    @NotBlank(message = "音色名称不能为空")
    @TableField("name")
    @Schema(description = "音色名称")
    private String name;

    /**
     * 音色描述
     */
//    @NotBlank(message = "音色描述不能为空")
    @TableField("description")
    @Schema(description = "音色描述")
    private String description;

    /**
     * 音频文件URL
     */
    @NotBlank(message = "音频文件URL不能为空")
    @TableField("audio_url")
    @Schema(description = "音频文件URL")
    private String audioUrl;
}
