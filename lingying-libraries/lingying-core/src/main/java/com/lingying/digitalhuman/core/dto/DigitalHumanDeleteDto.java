package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.lingying.digitalhuman.core.base.BasePageDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 视频生数字人
 *
 * @since: 2026/5/11
 */
@Data
@Schema(name = "DigitalHumanDeleteDto", description = "视频生数字人")
public class DigitalHumanDeleteDto {

    @NotNull
    @Schema(description = "数字人ID")
    private Long id;

}
