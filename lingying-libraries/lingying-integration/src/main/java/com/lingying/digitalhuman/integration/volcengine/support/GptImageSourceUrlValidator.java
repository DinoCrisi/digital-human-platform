package com.lingying.digitalhuman.integration.volcengine.support;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.volcengine.config.GptImageProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;

/**
 * gpt-image 源图/结果图 URL 校验（提交与消费侧共用，防御 SSRF）。
 */
@Component
public class GptImageSourceUrlValidator {

    @Resource
    private GptImageProperties properties;

    @Resource
    private OssService ossService;

    /**
     * 校验优化任务源图 URL：仅 https、限定扩展名、host 白名单或本 OSS bucket。
     */
    public void assertAllowedSourceUrl(String sourceImgUrl) {
        URI uri = parseHttpsUri(sourceImgUrl);
        String host = StrUtil.nullToEmpty(uri.getHost()).toLowerCase();
        assertImagePathExtension(uri.getPath());
        if (!isHostAllowedForSource(host, sourceImgUrl)) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
    }

    /**
     * 校验 gpt-image 返回的结果 URL（默认关闭；开启后仅允许网关 host 白名单）。
     */
    public void assertAllowedResultUrl(String resultUrl) {
        if (!Boolean.TRUE.equals(properties.getAllowResultUrlFetch())) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        URI uri = parseHttpsUri(resultUrl);
        String host = StrUtil.nullToEmpty(uri.getHost()).toLowerCase();
        if (isAllowedResultHost(host)) {
            return;
        }
        throw BusinessException.error("图片优化结果地址不合法");
    }

    public boolean isOwnBucketUrl(String url) {
        return ossService.isOwnBucketUrl(url);
    }

    private URI parseHttpsUri(String url) {
        if (StrUtil.isBlank(url)) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (Exception e) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
        return uri;
    }

    private void assertImagePathExtension(String path) {
        String lowerPath = StrUtil.nullToEmpty(path).toLowerCase();
        if (!(lowerPath.endsWith(".jpg")
                || lowerPath.endsWith(".jpeg")
                || lowerPath.endsWith(".png")
                || lowerPath.endsWith(".webp"))) {
            throw BusinessException.error("仅支持 jpg/png/webp 图片优化");
        }
    }

    private boolean isHostAllowedForSource(String host, String sourceImgUrl) {
        List<String> allowHosts = properties.getAllowSourceHosts() == null
                ? List.of()
                : properties.getAllowSourceHosts();
        boolean inWhitelist = allowHosts.stream()
                .filter(StrUtil::isNotBlank)
                .map(h -> h.trim().toLowerCase())
                .anyMatch(allowedHost -> host.equals(allowedHost) || host.endsWith("." + allowedHost));
        return inWhitelist || ossService.isOwnBucketUrl(sourceImgUrl);
    }

    private boolean isAllowedResultHost(String host) {
        if (StrUtil.isBlank(host)) {
            return false;
        }
        List<String> allowHosts = properties.getAllowResultHosts() == null
                ? List.of()
                : properties.getAllowResultHosts();
        boolean inList = allowHosts.stream()
                .filter(StrUtil::isNotBlank)
                .map(h -> h.trim().toLowerCase())
                .anyMatch(allowed -> host.equals(allowed) || host.endsWith("." + allowed));
        if (inList) {
            return true;
        }
        String baseHost = resolveBaseUrlHost();
        return StrUtil.isNotBlank(baseHost) && host.equals(baseHost);
    }

    private String resolveBaseUrlHost() {
        String baseUrl = properties.getBaseUrl();
        if (StrUtil.isBlank(baseUrl)) {
            return "";
        }
        try {
            return StrUtil.nullToEmpty(URI.create(baseUrl.trim()).getHost()).toLowerCase();
        } catch (Exception e) {
            return "";
        }
    }
}
