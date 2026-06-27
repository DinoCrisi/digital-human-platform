package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(name = "VideoProjectLibraryVo", description = "作品库信息")
public class VideoProjectLibraryVo {

    @Schema(description = "临期视频（7天内到期）")
    private List<VideoProjectVo> upcomingVideos;

    @Schema(description = "作品列表（不包括临期视频，分页）")
    private List<VideoProjectVo> videos;

    @Schema(description = "作品列表总条数（不含临期视频）")
    private Long total;

    @Schema(description = "当前页码")
    private Long current;

    @Schema(description = "每页条数")
    private Long size;

}
