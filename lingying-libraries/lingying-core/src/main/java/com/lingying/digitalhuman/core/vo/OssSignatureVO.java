package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 阿里云 OSS 客户端表单直传所需的签名参数对象
 */
@Data
@Schema(description = "OSS 签名授权响应对象")
public class OssSignatureVO {

    @Schema(description = "用户的 AccessKey ID", example = "LTAI_SANITIZED_PLACEHOLDER...")
    private String accessId;

    @Schema(description = "用户表单上传的策略 (Base64 编码的 JSON)", example = "eyJleHBpcmF0aW9uIjoyMDI2...")
    private String policy;

    @Schema(description = "对 policy 签名后的字符串", example = "v7S6Xp8j...")
    private String signature;

    @Schema(description = "限制前端只能上传到该指定的目录下", example = "user-upload/2026-05-07/")
    private String dir;

    @Schema(description = "OSS 访问域名", example = "https://my-bucket.oss-cn-hangzhou.aliyuncs.com")
    private String host;

    @Schema(description = "签名的过期时间（Unix 时间戳，单位：秒）", example = "1715054084")
    private String expire;
}