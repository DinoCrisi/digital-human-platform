package com.lingying.digitalhuman.web.controller;

import com.lingying.digitalhuman.core.vo.OssSignatureVO;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * OSS 存储控制器
 */
@Tag(name = "OSS 对象存储", description = "提供阿里云 OSS 上传签名及预签名 URL 获取功能")
@RestController
@RequestMapping("/api/oss")
public class OssController {

    @Autowired
    private OssService ossService;

    /**
     * 接口一：获取表单直传签名
     */
    @Operation(summary = "获取表单直传签名", description = "用于前端 Web 端直传文件到 OSS，通过服务端计算签名，避免泄露 AccessKey")
    @GetMapping("/signature")
    public OssSignatureVO getSignature() {
        return ossService.generatePostSignature();
    }

    /**
     * 接口二：获取 PUT 预签名 URL
     */
    @Operation(summary = "获取 PUT 预签名 URL", description = "生成一个具有时效性的临时上传链接，前端可直接通过 PUT 请求上传文件")
    @GetMapping("/presigned-url")
    public String getPresignedUrl(
            @Parameter(name = "fileName", description = "待上传的文件名称（包含后缀）", required = true, example = "avatar.png")
            @RequestParam(name = "fileName") String fileName) {
        // 显式指定 @RequestParam(name = "fileName") 可以强制映射参数名
        return ossService.generatePresignedUrl(fileName);
    }

}