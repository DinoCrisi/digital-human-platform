package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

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
@Schema(name = "AssetVoiceBindDto", description = "音色库表")
public class AssetVoiceBindDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 音色唯一标识
     */
    @NotNull(message = "音色ID不能为空")
    @Schema(description = "音色唯一标识")
    private Long id;

    /**
     * 要绑定的数字人ID列表
     **/
    @NotEmpty(message = "绑定的数字人ID列表不能为空") // 核心注解
    @Schema(description = "要绑定的数字人ID列表")
    private Set<Long> digitalHumanIds;

}
