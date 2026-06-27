package com.lingying.digitalhuman.integration.config;

import com.lingying.digitalhuman.integration.ai.config.AiRoutingProperties;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 集成模块自动配置：扫描 {@code com.lingying.digitalhuman.integration} 并启用路由属性。
 */
@Configuration
@ComponentScan("com.lingying.digitalhuman.integration")
@EnableConfigurationProperties({AiRoutingProperties.class, DigitalHumanRoutingProperties.class})
public class IntegrationAutoConfiguration {

}
