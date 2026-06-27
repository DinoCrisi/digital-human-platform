package com.lingying.digitalhuman.schedule.salescreative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Schema(description = "口播视频与空镜合成请求")
public class SalesBrollComposeRequest {

    @NotBlank
    @Schema(description = "口播成片 URL")
    private String mainVideoUrl;

    @Schema(description = "视频作品 ID（合成成功后回写 t_video_project.video_url 为插空镜成片）")
    private String videoProjectId;

    @Schema(description = "口播全文（用于按 scriptAnchor 对齐空镜插入时刻）")
    private String scriptText;

    @Schema(description = "时间轴帧率，默认 30")
    private Integer timelineFps = 30;

    @NotEmpty
    @Valid
    @Schema(description = "待插入的空镜片段（按时间轴顺序）")
    private List<SalesBrollComposeInsert> inserts = new ArrayList<>();
}
