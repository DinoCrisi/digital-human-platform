package com.lingying.digitalhuman.web;


import com.lingying.digitalhuman.integration.aliyun.OssService;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;

/**
 * OssService 单元测试
 */
@Slf4j
@SpringBootTest
public class OssServiceTest {

    @Resource
    private OssService ossService;

    @Test
    public void testUploadFromUrl() {
        // 该测试依赖可访问的外部临时 URL + 可写 OSS 凭证，CI/本机环境不一定具备。
        // 未显式开启时跳过，避免环境波动导致测试不稳定。
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getenv("RUN_OSS_INTEGRATION_TEST")),
                "skip oss integration test (set RUN_OSS_INTEGRATION_TEST=true to enable)");

        // 1. 准备测试数据（使用你之前报错的那个火山引擎 URL 进行复现测试）
        String sourceUrl = "https://${API_KEY:please-set-me}/doubao-seedance-2-0/02178013809631300000000000000000000ffffac18235beba915.mp4?X-Tos-Algorithm=TOS4-HMAC-SHA256&X-Tos-Credential=AKLT_SANITIZED_PLACEHOLDER%2F20260530%2Fcn-beijing%2Ftos%2Frequest&X-Tos-Date=20260530T105236Z&X-Tos-Expires=86400&X-Tos-Signature=407fb107c5a1f1552a2ee4cc6925ccb92aae62ff6f6eaed962be5ab8cb2a4a1f&X-Tos-SignedHeaders=host";

        // 设定一个专门用于测试的 prefix，避免污染正式数据
        String keyPrefix = "lingying/test-video/local-test";
        Long digitalHumanId = 99999L; // 模拟的数字人 ID

        log.info("开始测试转存 URL: {}", sourceUrl);

        try {
            // 2. 执行转存方法
            String ossResultUrl = ossService.uploadFromUrl(sourceUrl, keyPrefix, digitalHumanId);

            // 3. 断言与结果输出
            log.info("✅ 转存成功！OSS 访问地址为: {}", ossResultUrl);
            Assertions.assertNotNull(ossResultUrl, "返回的 OSS URL 不应为空");
            Assertions.assertTrue(ossResultUrl.startsWith("https://"), "返回的 OSS URL 格式应该以 https 开头");

        } catch (Exception e) {
            log.error("❌ 转存失败，出现异常:", e);
            Assertions.fail("测试不通过，上传过程中抛出了异常: " + e.getMessage());
        }
    }
}