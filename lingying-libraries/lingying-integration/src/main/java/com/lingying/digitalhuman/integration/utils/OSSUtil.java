package com.lingying.digitalhuman.integration.utils;

/**
 * OSS 媒体处理 URL 拼接工具（视频截帧封面等）。
 */
public class OSSUtil {

    /**
     * 为 OSS 视频 URL 追加截帧参数，得到 JPG 封面地址。
     *
     * @param videoUrl 原始视频 URL，非 http 开头时原样返回
     * @return 带 {@code x-oss-process=video/snapshot} 的 URL
     */
    public static String getSimpleCover(String videoUrl) {
        if (videoUrl == null || !videoUrl.contains("http")) return videoUrl;

        // t_1000: 第一秒, f_jpg: 格式, m_fast: 快速截图
        String suffix = "x-oss-process=video/snapshot,t_1000,f_jpg,m_fast";

        return videoUrl.contains("?") ? videoUrl + "&" + suffix : videoUrl + "?" + suffix;
    }
}
