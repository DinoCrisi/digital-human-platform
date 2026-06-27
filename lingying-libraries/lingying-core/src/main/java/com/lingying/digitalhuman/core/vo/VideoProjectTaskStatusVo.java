package com.lingying.digitalhuman.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 视频作品任务状态（轮询/SSE 兜底）
 */
@Getter
@Setter
@Schema(name = "VideoProjectTaskStatusVo", description = "视频作品任务状态")
public class VideoProjectTaskStatusVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "作品ID")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "状态: 3-排队中, 0-生成中, 1-成功, 2-失败")
    private Integer status;

    @Schema(description = "预合成音频URL")
    private String resultAudioUrl;

    @Schema(description = "视频封面URL")
    private String coverUrl;

    @Schema(description = "最终生成的视频URL")
    private String videoUrl;

    @Schema(description = "时长(秒)")
    private Integer duration;

    @Schema(description = "失败原因（用户可读，仅失败态有值）")
    private String errorMsg;

    @Schema(description = "生成开始时间（结束排队开始生成）")
    private LocalDateTime generatorStartTime;

    @Schema(description = "视频生成时长预估（单位秒）")
    private Long generatorTotalTime;
}
