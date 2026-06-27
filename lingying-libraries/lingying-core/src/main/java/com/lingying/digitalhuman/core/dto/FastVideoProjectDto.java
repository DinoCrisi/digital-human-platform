package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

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
@Schema(name = "FastVideoProjectDto", description = "视频作品表")
public class FastVideoProjectDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "视频名称")
    @NotBlank(message = "视频名称不能为空")
    @TableField("title")
    private String title;

    @Schema(description = "口播文案快照")
    @NotBlank(message = "口播文案不能为空")
    @TableField("script_text")
    private String scriptText;

    @Schema(description = "AI合成后的结果音频URL")
    @NotBlank(message = "未预合成音频")
    @TableField("result_audio_url")
    private String resultAudioUrl;

    /**
     * 音频时长（单位秒）
     **/
    @Schema(description = "音频时长（单位秒）")
    @NotNull(message = "未提供音频时长")
    private Integer voiceDuration;

    @NotNull(message = "未选择训练视频文件夹")
    @Schema(description = "文件夹ID")
    private Long folderId;

}
