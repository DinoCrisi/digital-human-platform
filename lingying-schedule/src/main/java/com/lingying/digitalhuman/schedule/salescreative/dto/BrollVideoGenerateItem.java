package com.lingying.digitalhuman.schedule.salescreative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "单条空镜 Seedance 文生视频结果")
public class BrollVideoGenerateItem {

    private String shotId;

    private Integer segmentIndex;

    @Schema(description = "空镜插入时间轴首帧（含，从 0 起算）")
    private Integer insertStartFrame;

    @Schema(description = "空镜插入时间轴尾帧（含）")
    private Integer insertEndFrame;

    @Schema(description = "插入起始秒（与首帧对应）")
    private Double insertStartSec;

    @Schema(description = "插入结束秒（与尾帧对应）")
    private Double insertEndSec;

    @Schema(description = "本条空镜展示/生成时长（秒），与 scriptAnchor 口播片段对齐")
    private Double durationSec;

    @Schema(description = "Seedance 文生视频英文提示词")
    private String videoPrompt;

    /**
     * stub-未配置跳过 | success | failed
     */
    private String status;

    /** 空镜视频片段 URL（mp4） */
    private String videoUrl;

    @Schema(description = "口播锚点句，用于对齐插入时间轴")
    private String scriptAnchor;

    private String message;
}
