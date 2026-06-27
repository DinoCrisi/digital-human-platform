package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 抖音视频数据实体类
 */
@Data
public class DouyinVideoData {

    /**
     * 视频唯一标识 ID
     **/
    private String videoId;

    /**
     * 视频播放量
     **/
    @Schema(description = "视频播放量")
    private long playCount;

    /**
     * 视频点赞数
     **/
    @Schema(description = "视频点赞数")
    private long diggCount;

    /**
     * 视频评论数
     **/
    @Schema(description = "视频评论数")
    private long commentCount;

    /**
     * 视频分享数
     **/
    @Schema(description = "视频分享数")
    private long shareCount;

    /**
     * 视频收藏数
     **/
    @Schema(description = "视频收藏数")
    private long collectCount;

    /**
     * 视频封面链接
     **/
    @Schema(description = "视频封面链接")
    private String coverUrl;

    /**
     * 视频作者名称
     **/
    @Schema(description = "视频作者名称")
    private String authorName;

    /**
     * 视频发布时间 (格式: yyyy-MM-dd HH:mm:ss)
     **/
    @Schema(description = "视频发布时间(格式: yyyy-MM-dd HH:mm:ss)")
    private String createTime;
}