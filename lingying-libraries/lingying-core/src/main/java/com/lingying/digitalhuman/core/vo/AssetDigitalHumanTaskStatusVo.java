package com.lingying.digitalhuman.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * 数字人任务状态（轮询/SSE 兜底）
 */
@Getter
@Setter
@Schema(name = "AssetDigitalHumanTaskStatusVo", description = "数字人任务状态")
public class AssetDigitalHumanTaskStatusVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "数字人ID")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "状态: 0-生成中, 1-生成成功, 2-生成失败, 3-授权失败")
    private Integer status;

    @Schema(description = "封面/预览图URL")
    private String coverUrl;

    @Schema(description = "训练视频URL")
    private String trainingVideoUrl;

    @Schema(description = "失败原因（用户可读，仅失败态有值）")
    private String errorMsg;
}
