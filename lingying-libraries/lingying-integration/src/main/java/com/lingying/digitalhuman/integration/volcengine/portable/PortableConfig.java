package com.lingying.digitalhuman.integration.volcengine.portable;

import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 火山方舟 HTTP Bean 注册（配置统一在 integration.doubao）
 */
@Configuration
@ConditionalOnProperty(prefix = "integration.doubao", name = "api-key")
public class PortableConfig {

    @Bean
    @ConditionalOnProperty(prefix = "integration.doubao.portable", name = "enabled", havingValue = "true", matchIfMissing = true)
    public PortableRealPersonVideoConfig portableRealPersonVideoConfig(DoubaoProperties properties) {
        PortableRealPersonVideoConfig config = properties.toPortableVideoConfig();
        config.validateBearer();
        return config;
    }

    @Bean
    @ConditionalOnProperty(prefix = "integration.doubao.portable", name = "enabled", havingValue = "true", matchIfMissing = true)
    public PortableTextToImageService portableTextToImageService(PortableRealPersonVideoConfig config) {
        return new PortableTextToImageService(config);
    }

    @Bean
    @ConditionalOnProperty(prefix = "integration.doubao.portable", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnExpression("!'${integration.doubao.portable.private-asset.access-key:}'.isBlank() && !'${integration.doubao.portable.private-asset.secret-key:}'.isBlank()")
    public PortableRealPersonImageToVideoService portableRealPersonImageToVideoService(
            PortableRealPersonVideoConfig config) {
        return new PortableRealPersonImageToVideoService(config);
    }
}
