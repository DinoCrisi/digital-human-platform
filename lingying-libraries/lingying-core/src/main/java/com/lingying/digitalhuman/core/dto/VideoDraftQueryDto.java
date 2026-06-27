package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

/**
 * <p>
 * 视频创作草稿表
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Getter
@Setter
@ToString
@TableName("t_video_draft")
@Schema(name = "VideoDraftQueryDto", description = "视频创作草稿表")
public class VideoDraftQueryDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 草稿/视频标题
     */
    @Schema(description = "草稿/视频标题")
    private String title;

    /**
     * 用户ID
     */
    @Schema(description = "用户ID", hidden = true)
    private Long userId;

}
