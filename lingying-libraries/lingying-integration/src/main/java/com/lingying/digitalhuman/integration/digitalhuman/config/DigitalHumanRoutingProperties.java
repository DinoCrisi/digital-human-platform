package com.lingying.digitalhuman.integration.digitalhuman.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 数字人域路由：与 AI 域 {@code integration.ai} 独立配置。
 */
@Data
@ConfigurationProperties(prefix = "integration.digital-human")
public class DigitalHumanRoutingProperties {

    /**
     * 当前启用的数字人厂商，如 duix。
     */
    private String provider = com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum.DUIX.getCode();

    /**
     * 视频生数字人：Duix 训练卡住补偿阈值（分钟）。
     */
    private int dhGenDuixStuckMinutes = 10;

    /**
     * 视频作品卡住补偿阈值（分钟）。
     */
    private int videoProjectStuckMinutes = 30;

    /**
     * 销售创作 Duix 口播：有在途标记时开始轮询的最小间隔（分钟）。
     */
    private int videoProjectDuixPollMinutes = 5;

    /**
     * 销售创作 Duix 口播：第三方长时等待硬超时（小时），超时后仍处理中才判失败。
     */
    private int videoProjectDuixMaxWaitHours = 48;

    /**
     * 训练视频长时间 trainingStatus=0（未训练）补偿阈值（分钟）。
     */
    private int trainingVideoStuckMinutes = 15;

    /**
     * 训练视频未训练状态是否允许自动补偿重投 MQ。
     */
    private boolean trainingVideoAutoCompensateEnabled = true;

    /**
     * 单条训练视频自动补偿最大次数，超过后停止自动重投，转用户手动重试。
     */
    private int trainingVideoAutoCompensateMaxAttempts = 3;

    /**
     * 训练视频自动补偿重投防抖窗口（秒），避免集群多实例重复投递。
     */
    private int trainingVideoCompensateDebounceSeconds = 120;

    /**
     * 视频作品无 thirdpartyTaskId 时是否允许自动补偿续跑。
     */
    private boolean videoProjectAutoResumeWithoutTaskIdEnabled = true;

    /**
     * 视频作品无 taskId 自动续跑最大次数，超过后转用户手动重试。
     */
    private int videoProjectAutoResumeWithoutTaskIdMaxAttempts = 3;

    /**
     * 无 taskId 且前置条件不足时，是否直接转为失败并提示用户重试。
     */
    private boolean videoProjectFailWhenResumePrerequisitesMissing = true;

    /**
     * 解析为强类型枚举，供配置校验与日志使用。
     */
    public com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum resolvedProvider() {
        return com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum.fromCode(provider);
    }
}
