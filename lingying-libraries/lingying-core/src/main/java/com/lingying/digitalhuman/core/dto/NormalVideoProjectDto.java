package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * <p>
 * 视频作品表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_video_project")
@Schema(name = "NormalVideoProjectDto", description = "视频作品表")
public class NormalVideoProjectDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "视频名称（选填，未填则使用生成时间作为默认名称，最多50字）")
    @Size(max = 50, message = "视频名称最多50字")
    @TableField("title")
    private String title;

    @Schema(description = "口播文案快照")
    @NotBlank(message = "口播文案不能为空")
    @TableField("script_text")
    private String scriptText;

    @Schema(description = "数字人ID（非第三方ID）")
    @NotNull(message = "数字人ID")
    private Long digitalHumanId;

    @Schema(description = "音色ID（非第三方ID）")
    @NotNull(message = "音色ID不能为空")
    private Long voiceId;


    @NotNull(message = "语调ID不能为空")
    @Schema(description = "语调ID")
    private Long voiceToneId;

//    @NotBlank(message = "语速不能为空")
    @Schema(description = "语速")
    private BigDecimal voiceSpeed;

}
