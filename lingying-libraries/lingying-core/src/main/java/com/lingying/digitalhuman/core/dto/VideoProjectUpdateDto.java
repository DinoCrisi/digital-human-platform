package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@Schema(name = "VideoProjectUpdateDto", description = "视频作品表")
public class VideoProjectUpdateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "作品ID不能为空")
    @Schema(description = "作品ID")
    @TableId(value = "id")
    private Long id;

    @Schema(description = "视频名称")
    @TableField("title")
    private String title;

    @Schema(description = "视频封面URL")
    @TableField("cover_url")
    private String coverUrl;

}
