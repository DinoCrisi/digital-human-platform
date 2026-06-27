package com.lingying.digitalhuman.tmpfeaturelimit;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "lingying.tmp.feature-limit")
public class TmpFeatureLimitProperties {

    /**
     * 总开关：关闭后不做任何拦截与扣次。
     */
    private boolean enabled = true;

    /**
     * 默认最大次数：启动补齐/懒初始化时使用。
     */
    private int defaultMaxLimit = 5;

    /**
     * 临时次数限制豁免：用于「销售创作台」等组合链路，把扣次集中到最终步骤（如合成）。
     *
     * <p>注意：豁免必须由服务端签发/校验（不可由前端随意伪造），否则会被绕过限额。</p>
     */
    private Bypass bypass = new Bypass();

    @Getter
    @Setter
    public static class Bypass {
        /**
         * 开关：关闭则完全不解析 token、不做豁免。
         */
        private boolean enabled = false;

        /**
         * HMAC token 密钥。为空时强制 fail-closed（即不豁免）。
         */
        private String tokenSecret = "";

        /**
         * token 允许的最大 TTL（秒），签发接口会裁剪到该上限。
         */
        private int tokenMaxTtlSeconds = 300;

        /**
         * 允许的 purpose（例如 sales-creative）。
         */
        private String allowedPurpose = "sales-creative";

        /**
         * 允许 bypass 的 featureCode 白名单（例如 IMG_GEN_DH/TEXT_GEN_DH/GEN_VIDEO_NORMAL）。
         */
        private java.util.Set<String> allowedFeatureCodes = java.util.Set.of();

        /**
         * 允许 bypass 的路径白名单（例如 /web/assetDigitalHuman/imgGenDH 等）。
         */
        private java.util.Set<String> allowedPaths = java.util.Set.of();
    }
}

