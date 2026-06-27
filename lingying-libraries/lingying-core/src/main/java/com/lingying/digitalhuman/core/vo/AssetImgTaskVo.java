package com.lingying.digitalhuman.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 文生图任务状态
 */
@Data
@Schema(name = "AssetImgTaskVo", description = "文生图任务状态")
public class AssetImgTaskVo implements Serializable {

    @Schema(description = "图片任务ID")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "生成的图片URL（成功时有值）")
    private String imgUrl;

    @Schema(description = "状态：0-生成中，1-生成成功，2-生成失败")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "失败原因（status=2 时返回）")
    private String errorMsg;
}
