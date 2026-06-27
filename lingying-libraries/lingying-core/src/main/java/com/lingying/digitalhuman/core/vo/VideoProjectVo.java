package com.lingying.digitalhuman.core.vo;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import com.lingying.digitalhuman.core.util.VideoProjectTimeDisplay;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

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
@Schema(name = "VideoProjectVo", description = "视频作品表")
public class VideoProjectVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "作品ID")
    @TableId(value = "id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "视频名称")
    @TableField("title")
    private String title;

    @Schema(description = "使用的数字人ID")
    @TableField("digital_human_id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long digitalHumanId;

    @Schema(description = "数字人名称")
    private String digitalHumanName;

    @Schema(description = "使用的音色ID")
    @TableField("voice_id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long voiceId;

    @Schema(description = "使用的音色名称")
    private String voiceName; // 修复：这里原先被错误定义成了 Long

    @Schema(description = "口播文案快照")
    @TableField("script_text")
    private String scriptText;

    @Schema(description = "预合成音频URL")
    @TableField("result_audio_url")
    private String resultAudioUrl;

    @Schema(description = "视频封面URL")
    @TableField("cover_url")
    private String coverUrl;

    @Schema(description = "最终生成的视频URL")
    @TableField("video_url")
    private String videoUrl;

    @Schema(description = "时长(秒)")
    @TableField("duration")
    private Integer duration;

    @Schema(description = "分辨率标识")
    @TableField("resolution")
    private String resolution;

    @Schema(description = "失败原因（用户可读，兼容字段）")
    private String reason;

    @Schema(description = "失败原因（用户可读）")
    private String failReason;

    @Schema(description = "状态: 3-排队中, 0-生成中, 1-成功, 2-失败")
    @TableField("status")
    private Integer status;

    @Schema(description = "生成开始时间（视频结束排队开始生成）")
    @TableField("generator_start_time")
    private LocalDateTime generatorStartTime;

    @Schema(description = "视频生成时长预估（单位秒）")
    @TableField("generator_total_time")
    private Long generatorTotalTime;

    @Schema(description = "生成提交时间")
    @TableField("created_at")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField("updated_at")
    private LocalDateTime updatedAt;

    public Long getGeneratorTotalTime() {
        return VideoProjectTimeDisplay.resolveGeneratorTotalSeconds(generatorTotalTime);
    }
}