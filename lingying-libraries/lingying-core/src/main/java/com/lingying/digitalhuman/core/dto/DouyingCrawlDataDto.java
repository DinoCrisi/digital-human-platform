package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 抖音视频数据爬取参数
 */
@Data
@Schema(name = "DouyingCrawlDataDto", description = "文案创作请求")
public class DouyingCrawlDataDto {

    /**
     * 抖音视频URL
     **/
    @NotNull(message = "抖音视频分享链接不能为空")
    @Schema(description = "抖音视频URL")
    private String videoUrl;
}
