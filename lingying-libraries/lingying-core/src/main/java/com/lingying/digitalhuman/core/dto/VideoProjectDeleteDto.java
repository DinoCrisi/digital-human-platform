package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(name = "VideoProjectDeleteDto", description = "视频作品表")
public class VideoProjectDeleteDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "作品ID不能为空")
    @Schema(description = "作品ID")
    @TableId(value = "id")
    private Long id;

}
