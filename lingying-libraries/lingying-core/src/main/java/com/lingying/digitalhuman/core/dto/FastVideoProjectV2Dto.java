package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * 快速创作 v2：与常规视频共用 Duix「文案驱动」生成，不再依赖预合成音频。
 * <p>不包含常规创作中的语调/语速等调节参数，对应 Duix 侧走默认；请勿与 {@link NormalVideoProjectDto} 的 voiceToneId、voiceSpeed 混用。</p>
 * <ul>
 *   <li>{@code trainingType=1} 新上传：需 folderId、训练视频文件信息、口播文案；{@code voiceId=-1} 表示占位，训成后用训练视频绑定音色；也可传<strong>已训练音色 ID</strong>，训成后仍用该音色生成</li>
 *   <li>{@code trainingType=2} 已有视频：需 trainingVideoId、真实 voiceId、口播文案</li>
 * </ul>
 */
@Getter
@Setter
@TableName("t_video_project")
@Schema(name = "FastVideoProjectV2Dto", description = "快速创作 v2")
public class FastVideoProjectV2Dto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "视频名称")
    @TableField("title")
    private String title;

    @Schema(description = "口播文案快照")
    @NotBlank(message = "口播文案不能为空")
    @TableField("script_text")
    private String scriptText;

    @Schema(description = "训练视频选取类型：1 本页新上传（需先训练） 2 已有训练视频")
    private Integer trainingType;

    // ---- NEW_UPLOAD (1) ----

    @Schema(description = "文件夹ID（已废弃；trainingType=1 将自动归档到用户默认文件夹）")
    private Long folderId;

    @Schema(description = "训练视频名称/原文件名（trainingType=1 必填）")
    private String trainingVideoName;

    @Schema(description = "训练视频存储 URL（trainingType=1 必填）")
    private String trainingVideoUrl;

    @Schema(description = "训练视频时长秒（trainingType=1 必填）")
    private Integer trainingVideoDuration;

    @Schema(description = "训练视频文件大小字节（trainingType=1 必填）")
    private Long trainingVideoFileSize;

    // ---- EXISTING (2) ----

    @Schema(description = "训练视频主键（trainingType=2 必填）")
    private Long trainingVideoId;

    @Schema(description = "音色主键：-1 表示占位/训练后用视频绑定音色（仅 trainingType=1）；可传已训练音色；trainingType=2 必须为真实音色ID")
    private Long voiceId;

    @Schema(description = "新上传训练视频及其自动生成音色是否保存：1 保存，0 不保存（仅 trainingType=1 生效）")
    private Integer saveTrainingVideoAndVoice;
}
