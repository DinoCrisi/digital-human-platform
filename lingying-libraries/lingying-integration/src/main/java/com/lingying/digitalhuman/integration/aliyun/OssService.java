package com.lingying.digitalhuman.integration.aliyun;

import com.aliyun.oss.HttpMethod;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.utils.BinaryUtil;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import com.aliyun.oss.model.GetObjectRequest;
import com.aliyun.oss.model.MatchMode;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.PolicyConditions;
import com.lingying.digitalhuman.core.vo.OssSignatureVO;
import com.lingying.digitalhuman.integration.http.VolcPooledHttpClient;
import com.lingying.digitalhuman.integration.utils.MediaUrlClassifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/**
 * 阿里云 OSS 服务类
 * 负责生成前端直传所需的签名参数或临时 URL
 */
@Slf4j
@Service
public class OssService {
    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 120_000;

    @Resource
    AliyunProperties properties;

    private OSS ossClient;

    /**
     * Bean 初始化时创建 OSS 客户端实例
     */
    @PostConstruct
    public void init() {
        String accessKeyId = properties.getAccessKeyId();
        String accessKeySecret = properties.getAccessKeySecret();
        AliyunProperties.Oss oss = properties.getOss();
        String endpoint = oss.getEndpoint();

        this.ossClient = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
        log.info("阿里云 OSS 客户端初始化成功");
    }

    /**
     * Bean 销毁时关闭 OSS 客户端，释放资源
     */
    @PreDestroy
    public void destroy() {
        if (this.ossClient != null) {
            this.ossClient.shutdown();
            log.info("阿里云 OSS 客户端已关闭");
        }
    }

    /**
     * 方案一：生成 Post Policy 表单直传的签名参数 (推荐 Web 端使用)
     * 前端拿到这些参数后，可以直接构建 FormData 使用 POST 方法上传文件。
     */
    public OssSignatureVO generatePostSignature() {
        String accessKeyId = properties.getAccessKeyId();
        String accessKeySecret = properties.getAccessKeySecret();
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        String endpoint = oss.getEndpoint();
        // 设置签名的有效时间（例如：30分钟）
        long expireTime = 30 * 60;
        long expireEndTime = System.currentTimeMillis() + expireTime * 1000;
        Date expiration = new Date(expireEndTime);

        // 生成存储目录（按日期划分，例如：2026-05-07/）
        String format = new SimpleDateFormat("yyyy-MM-ddHH-mm-ss").format(new Date());
        String dir = "lingying/%s/".formatted(format);

        // 构建目标主机 URL (如果是 https，请修改为 https)
        String host = "https://" + bucketName + "." + endpoint;

        try {
            // 配置上传策略
            PolicyConditions policyConds = new PolicyConditions();
            // 限制上传文件的大小 (例如：最大 100MB)
            policyConds.addConditionItem(PolicyConditions.COND_CONTENT_LENGTH_RANGE, 0, 104857600 * 20);
//            policyConds.addConditionItem(PolicyConditions.COND_CONTENT_LENGTH_RANGE, 0, 104857600);
            // 限制上传的文件名必须以指定的前缀 (dir) 开始
            policyConds.addConditionItem(MatchMode.StartWith, PolicyConditions.COND_KEY, dir);
            // 禁止同名文件覆盖
//            policyConds.addConditionItem(MatchMode.Exact, "x-oss-forbid-overwrite", "true");
            // 1. 生成 Policy
            String postPolicy = ossClient.generatePostPolicy(expiration, policyConds);
            byte[] binaryData = postPolicy.getBytes(StandardCharsets.UTF_8);
            String encodedPolicy = BinaryUtil.toBase64String(binaryData);

            // 2. 生成签名
            String postSignature = ossClient.calculatePostSignature(postPolicy);

            // 3. 封装返回对象
            OssSignatureVO vo = new OssSignatureVO();
            vo.setAccessId(accessKeyId);
            vo.setPolicy(encodedPolicy);
            vo.setSignature(postSignature);
            vo.setDir(dir);
            vo.setHost(host);
            vo.setExpire(String.valueOf(expireEndTime / 1000));

            return vo;
        } catch (Exception e) {
            log.error("生成 OSS 签名失败", e);
            throw new RuntimeException("生成上传签名失败");
        }
    }

    /**
     * 方案二：生成预签名 URL (适用于简单的单文件 PUT 上传)
     * * @param fileName 期望保存在 OSS 中的文件名（包含路径）
     *
     * @return 预签名 URL 字符串
     */
    public String generatePresignedUrl(String fileName) {
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        Date expiration = new Date(System.currentTimeMillis() + 10 * 60 * 1000);

        GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(bucketName, fileName, HttpMethod.PUT);
        request.setExpiration(expiration);

        // --- 核心修正点 ---
        // 获取文件的后缀名并映射成对应的 Content-Type
        // 或者简单处理：如果要上传视频，这里必须显式指定
        String contentType = determineContentType(fileName);
        request.setContentType(contentType);
        // -----------------

        return ossClient.generatePresignedUrl(request).toString();
    }

    // 简单的类型判断逻辑
    private String determineContentType(String fileName) {
        if (fileName.endsWith(".mp4")) return "video/mp4";
        if (fileName.endsWith(".png")) return "image/png";
        if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    /**
     * 判断 URL 是否指向当前配置的 OSS Bucket（永久训练视频等）。
     */
    public boolean isOwnBucketUrl(String url) {
        AliyunProperties.Oss oss = properties.getOss();
        return MediaUrlClassifier.isOwnOssUrl(url, oss.getBucketName(), oss.getEndpoint());
    }

    /**
     * 服务端将外部 URL 文件流直接转存到 OSS，并返回公网访问 URL。
     * 不落本地磁盘，避免额外 IO。
     */
    public String uploadFromUrl(String sourceUrl, String keyPrefix, Long digitalHumanId) {
        if (!StringUtils.hasText(sourceUrl)) {
            throw new RuntimeException("待上传 URL 不能为空");
        }
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        String endpoint = oss.getEndpoint();
        String objectKey = buildObjectKey(sourceUrl, keyPrefix, digitalHumanId);

        try {
            VolcPooledHttpClient.download(sourceUrl, null, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS,
                    (inputStream, contentLength) -> {
                        ObjectMetadata metadata = new ObjectMetadata();
                        metadata.setContentType(determineContentType(objectKey));
                        if (contentLength > 0) {
                            metadata.setContentLength(contentLength);
                        }
                        ossClient.putObject(bucketName, objectKey, inputStream, metadata);
                    });
            return "https://" + bucketName + "." + endpoint + "/" + objectKey;
        } catch (Exception e) {
            log.error("URL 转存 OSS 失败, sourceUrl={}, objectKey={}", sourceUrl, objectKey, e);
            throw new RuntimeException("上传视频到 OSS 失败");
        }
    }

    /**
     * 若 URL 指向当前配置的 OSS Bucket，则用 SDK 下载到本地（避免公网 HTTP/系统代理导致超时）。
     *
     * @return true 表示已成功下载；false 表示非本 Bucket URL，调用方应走 HTTP 下载
     */
    public boolean tryDownloadToFile(String fileUrl, Path dest) {
        Optional<String> objectKey = resolveObjectKeyIfOwnBucket(fileUrl);
        if (objectKey.isEmpty()) {
            return false;
        }
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        try {
            if (dest.getParent() != null) {
                Files.createDirectories(dest.getParent());
            }
            GetObjectRequest request = new GetObjectRequest(bucketName, objectKey.get());
            ossClient.getObject(request, dest.toFile());
            return Files.isRegularFile(dest) && Files.size(dest) > 0;
        } catch (Exception e) {
            log.warn("OSS SDK 下载失败，将回退 HTTP: bucket={}, key={}, url={}",
                    bucketName, objectKey.get(), fileUrl, e);
            try {
                Files.deleteIfExists(dest);
            } catch (Exception ignored) {
                // ignore
            }
            return false;
        }
    }

    /**
     * 下载本 OSS bucket 公网 URL 对应对象（不走 HTTP，避免代理/超时）。
     */
    public byte[] downloadOwnBucketUrlBytes(String fileUrl) {
        Optional<String> objectKey = resolveObjectKeyIfOwnBucket(fileUrl);
        if (objectKey.isEmpty()) {
            throw new RuntimeException("非本 Bucket OSS URL");
        }
        return downloadObjectBytes(objectKey.get());
    }

    private Optional<String> resolveObjectKeyIfOwnBucket(String fileUrl) {
        if (!isOwnBucketUrl(fileUrl)) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(fileUrl.trim());
            String path = uri.getPath();
            if (!StringUtils.hasText(path)) {
                return Optional.empty();
            }
            String key = path.startsWith("/") ? path.substring(1) : path;
            return StringUtils.hasText(key) ? Optional.of(key) : Optional.empty();
        } catch (Exception e) {
            log.debug("解析 OSS URL 失败: {}", fileUrl, e);
            return Optional.empty();
        }
    }

    public String uploadLocalFile(Path localFile, String keyPrefix) {
        if (localFile == null || !Files.isRegularFile(localFile)) {
            throw new RuntimeException("待上传本地文件不存在");
        }
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        String endpoint = oss.getEndpoint();
        String objectKey = buildObjectKey(localFile.getFileName().toString(), keyPrefix, null);
        try (InputStream inputStream = Files.newInputStream(localFile)) {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType(determineContentType(objectKey));
            metadata.setContentLength(Files.size(localFile));
            ossClient.putObject(bucketName, objectKey, inputStream, metadata);
            return "https://" + bucketName + "." + endpoint + "/" + objectKey;
        } catch (Exception e) {
            log.error("本地文件上传 OSS 失败, file={}, objectKey={}", localFile, objectKey, e);
            throw new RuntimeException("上传本地视频到 OSS 失败");
        }
    }

    /**
     * 上传字节数组到指定 objectKey，返回公网访问 URL。
     */
    public String uploadBytes(byte[] bytes, String objectKey, String contentType) {
        if (bytes == null || bytes.length == 0) {
            throw new RuntimeException("待上传内容为空");
        }
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        String endpoint = oss.getEndpoint();
        try {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(bytes.length);
            metadata.setContentType(StringUtils.hasText(contentType) ? contentType : "application/octet-stream");
            ossClient.putObject(bucketName, objectKey, new java.io.ByteArrayInputStream(bytes), metadata);
            return "https://" + bucketName + "." + endpoint + "/" + objectKey;
        } catch (Exception e) {
            log.error("字节上传 OSS 失败, objectKey={}", objectKey, e);
            throw new RuntimeException("上传 OSS 失败");
        }
    }

    /**
     * 按 objectKey 下载对象内容为字节数组。
     */
    public byte[] downloadObjectBytes(String objectKey) {
        if (!StringUtils.hasText(objectKey)) {
            throw new RuntimeException("objectKey 不能为空");
        }
        AliyunProperties.Oss oss = properties.getOss();
        String bucketName = oss.getBucketName();
        try (InputStream inputStream = ossClient.getObject(bucketName, objectKey).getObjectContent()) {
            return inputStream.readAllBytes();
        } catch (Exception e) {
            log.error("OSS 下载失败, objectKey={}", objectKey, e);
            throw new RuntimeException("OSS 下载失败");
        }
    }

    private String buildObjectKey(String sourceUrl, String keyPrefix, Long digitalHumanId) {
        String normalizedPrefix = StringUtils.hasText(keyPrefix) ? keyPrefix.trim() : "lingying/generated-video";
        if (normalizedPrefix.endsWith("/")) {
            normalizedPrefix = normalizedPrefix.substring(0, normalizedPrefix.length() - 1);
        }
        String idPart = digitalHumanId == null ? "unknown" : String.valueOf(digitalHumanId);
        String ext = ".mp4";
        String lowerUrl = sourceUrl.toLowerCase(Locale.ROOT);
        if (lowerUrl.contains(".mov")) {
            ext = ".mov";
        } else if (lowerUrl.contains(".mkv")) {
            ext = ".mkv";
        } else if (lowerUrl.contains(".webm")) {
            ext = ".webm";
        }
        return normalizedPrefix + "/" + idPart + "/" + UUID.randomUUID() + ext;
    }
}