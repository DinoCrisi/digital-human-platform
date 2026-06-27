package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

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
@Schema(name = "VideoProject", description = "视频作品表")
public class VideoProject implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "作品ID")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "用户ID")
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    private Long userId;

    @Schema(description = "视频名称")
    @TableField("title")
    private String title;

    @Schema(description = "使用的数字人ID")
    @TableField("digital_human_id")
    private Long digitalHumanId;

    @Schema(description = "使用的音色ID")
    @TableField("voice_id")
    private Long voiceId;

    @Schema(description = "使用的训练视频ID（快速创作）")
    @TableField("training_video_id")
    private Long trainingVideoId;

    @Schema(description = "第三方数字人ID（训练视频和数字人都有这个第三方ID）")
    @TableField("thirdparty_dh_id")
    private String thirdpartyDhId;

    @Schema(description = "第三方音色ID")
    @TableField("thirdparty_voice_id")
    private String thirdpartyVoiceId;

    @Schema(description = "第三方任务ID")
    @TableField("thirdparty_task_id")
    private String thirdpartyTaskId;

    @Schema(description = "口播视频合成数字人厂商编码，如 duix")
    @TableField("dh_provider_code")
    private String dhProviderCode;

    @Schema(description = "生成开始时间（视频结束排队开始生成）")
    @TableField("generator_start_time")
    private LocalDateTime generatorStartTime;

    @Schema(description = "视频生成时长预估（单位秒）")
    @TableField("generator_total_time")
    private Long generatorTotalTime;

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

    @Schema(description = "创建类型 1 快速创作 2 常规创作 3 销售创作")
    @TableField("create_type")
    private Integer createType;

    @Schema(description = "销售编排配置（销售创作台专用）")
    @TableField("pipeline_context")
    private String pipelineContext;

    @Schema(description = "快速创作类型 1 新上传训练视频 2 选择已有训练视频")
    @TableField("fast_training_source")
    private Integer fastTrainingSource;

    @Schema(description = "分辨率标识")
    @TableField("resolution")
    private String resolution;

    @Schema(description = "失败原因")
    @TableField("reason")
    private String reason;

    @Schema(description = "状态: 3-排队中, 0-生成中, 1-成功, 2-失败")
    @TableField("status")
    private Integer status;

    @Schema(description = "情感基调提示词快照（来自 t_prompt_dict）")
    @TableField("emotional_tone")
    private String emotionalTone;

    @Schema(description = "Duix instruct 提示词快照（与情感基调一致，兼容历史字段）")
    @TableField("voice_tone")
    private String voiceTone;

    @Schema(description = "语速系数，可为空（如快速创作走 Duix 默认）")
    @TableField("voice_speed")
    private BigDecimal voiceSpeed;

    @TableLogic
    @Schema(description = "软删除标记 0 未删除 1 已删除")
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    private Integer isDeleted;

    @Schema(description = "生成提交时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
