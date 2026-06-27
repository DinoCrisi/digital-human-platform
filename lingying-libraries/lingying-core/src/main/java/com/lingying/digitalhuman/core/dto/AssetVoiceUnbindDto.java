package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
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
@Schema(name = "AssetVoiceUnbindDto", description = "音色库表")
public class AssetVoiceUnbindDto implements Serializable {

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
    @NotNull(message = "要解绑的数字人ID") // 核心注解
    @Schema(description = "要解绑的数字人ID")
    private Long digitalHumanId;

}
