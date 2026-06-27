package com.lingying.digitalhuman.integration.volcengine.portable;

import com.lingying.digitalhuman.common.exception.BusinessException;

/**
 * 拷贝到目标项目后，用 setter 或构造填充即可；不依赖 Spring。
 *
 * <p>两套凭证：</p>
 * <ul>
 *   <li>私域素材（AK/SK）：把用户上传后的 <b>公网可访问</b> 图片 URL 登记为 {@code asset://}；</li>
 *   <li>Seedance 2.0 任务（Bearer）：用方舟 {@code ark-...} token 调 {@code /contents/generations/tasks}。</li>
 * </ul>
 */
public class PortableRealPersonVideoConfig {

    /**
     * 方舟网关，如 https://ark.cn-beijing.volces.com/api/v3
     */
    private String seedance2BaseUrl = "https://ark.cn-beijing.volces.com/api/v3";
    /**
     * Seedance 2.0 模型 ID
     */
    private String seedance2Model = "doubao-seedance-2-0-260128";
    private String seedance2BearerToken = "";

    private int seedance2ConnectTimeoutMs = 30000;
    private int seedance2ReadTimeoutMs = 180000;

    private String privateAssetHost = "ark.cn-beijing.volcengineapi.com";
    private String privateAssetRegion = "cn-beijing";
    private String privateAssetService = "ark";
    private String privateAssetSchema = "https";
    /**
     * 一般为 {@code /}
     */
    private String privateAssetPath = "/";
    private String privateAssetAccessKey = "";
    private String privateAssetSecretKey = "";
    private int privateAssetConnectTimeoutMs = 60000;
    private int privateAssetReadTimeoutMs = 180000;

    /**
     * 空或 default 表示不传 ProjectName，走控制台默认项目
     */
    private String privateAssetProjectName = "";
    /**
     * 非空则始终使用该组，不再按 userKey 自动建组
     */
    private String privateAssetFixedGroupId = "";
    private String groupNamePrefix = "portable-user-";
    private String groupDescriptionPrefix = "portable-auto-group-";

    private long pollImageActiveTimeoutMs = 120000L;
    private long pollIntervalMs = 3000L;
    private long pollMaxIntervalMs = 15000L;

    /**
     * 文生图默认尺寸（Seedream 5.0+ 要求总像素 ≥ 3686400，如 1920x1920）
     */
    private String defaultImageSize = "1920x1920";
    /**
     * 文生图默认响应格式
     */
    private String defaultImageResponseFormat = "url";
    /**
     * 文生图读超时
     */
    private int imageReadTimeoutMs = 120000;

    public String getDefaultImageSize() {
        return defaultImageSize;
    }

    public void setDefaultImageSize(String defaultImageSize) {
        this.defaultImageSize = defaultImageSize;
    }

    public String getDefaultImageResponseFormat() {
        return defaultImageResponseFormat;
    }

    public void setDefaultImageResponseFormat(String defaultImageResponseFormat) {
        this.defaultImageResponseFormat = defaultImageResponseFormat;
    }

    public int getImageReadTimeoutMs() {
        return imageReadTimeoutMs;
    }

    public void setImageReadTimeoutMs(int imageReadTimeoutMs) {
        this.imageReadTimeoutMs = imageReadTimeoutMs;
    }

    public String getSeedance2BaseUrl() {
        return seedance2BaseUrl;
    }

    public void setSeedance2BaseUrl(String seedance2BaseUrl) {
        this.seedance2BaseUrl = seedance2BaseUrl;
    }

    public String getSeedance2Model() {
        return seedance2Model;
    }

    public void setSeedance2Model(String seedance2Model) {
        this.seedance2Model = seedance2Model;
    }

    public String getSeedance2BearerToken() {
        return seedance2BearerToken;
    }

    public void setSeedance2BearerToken(String seedance2BearerToken) {
        this.seedance2BearerToken = seedance2BearerToken;
    }

    public int getSeedance2ConnectTimeoutMs() {
        return seedance2ConnectTimeoutMs;
    }

    public void setSeedance2ConnectTimeoutMs(int seedance2ConnectTimeoutMs) {
        this.seedance2ConnectTimeoutMs = seedance2ConnectTimeoutMs;
    }

    public int getSeedance2ReadTimeoutMs() {
        return seedance2ReadTimeoutMs;
    }

    public void setSeedance2ReadTimeoutMs(int seedance2ReadTimeoutMs) {
        this.seedance2ReadTimeoutMs = seedance2ReadTimeoutMs;
    }

    public String getPrivateAssetHost() {
        return privateAssetHost;
    }

    public void setPrivateAssetHost(String privateAssetHost) {
        this.privateAssetHost = privateAssetHost;
    }

    public String getPrivateAssetRegion() {
        return privateAssetRegion;
    }

    public void setPrivateAssetRegion(String privateAssetRegion) {
        this.privateAssetRegion = privateAssetRegion;
    }

    public String getPrivateAssetService() {
        return privateAssetService;
    }

    public void setPrivateAssetService(String privateAssetService) {
        this.privateAssetService = privateAssetService;
    }

    public String getPrivateAssetSchema() {
        return privateAssetSchema;
    }

    public void setPrivateAssetSchema(String privateAssetSchema) {
        this.privateAssetSchema = privateAssetSchema;
    }

    public String getPrivateAssetPath() {
        return privateAssetPath;
    }

    public void setPrivateAssetPath(String privateAssetPath) {
        this.privateAssetPath = privateAssetPath;
    }

    public String getPrivateAssetAccessKey() {
        return privateAssetAccessKey;
    }

    public void setPrivateAssetAccessKey(String privateAssetAccessKey) {
        this.privateAssetAccessKey = privateAssetAccessKey;
    }

    public String getPrivateAssetSecretKey() {
        return privateAssetSecretKey;
    }

    public void setPrivateAssetSecretKey(String privateAssetSecretKey) {
        this.privateAssetSecretKey = privateAssetSecretKey;
    }

    public int getPrivateAssetConnectTimeoutMs() {
        return privateAssetConnectTimeoutMs;
    }

    public void setPrivateAssetConnectTimeoutMs(int privateAssetConnectTimeoutMs) {
        this.privateAssetConnectTimeoutMs = privateAssetConnectTimeoutMs;
    }

    public int getPrivateAssetReadTimeoutMs() {
        return privateAssetReadTimeoutMs;
    }

    public void setPrivateAssetReadTimeoutMs(int privateAssetReadTimeoutMs) {
        this.privateAssetReadTimeoutMs = privateAssetReadTimeoutMs;
    }

    public String getPrivateAssetProjectName() {
        return privateAssetProjectName;
    }

    public void setPrivateAssetProjectName(String privateAssetProjectName) {
        this.privateAssetProjectName = privateAssetProjectName;
    }

    public String getPrivateAssetFixedGroupId() {
        return privateAssetFixedGroupId;
    }

    public void setPrivateAssetFixedGroupId(String privateAssetFixedGroupId) {
        this.privateAssetFixedGroupId = privateAssetFixedGroupId;
    }

    public String getGroupNamePrefix() {
        return groupNamePrefix;
    }

    public void setGroupNamePrefix(String groupNamePrefix) {
        this.groupNamePrefix = groupNamePrefix;
    }

    public String getGroupDescriptionPrefix() {
        return groupDescriptionPrefix;
    }

    public void setGroupDescriptionPrefix(String groupDescriptionPrefix) {
        this.groupDescriptionPrefix = groupDescriptionPrefix;
    }

    public long getPollImageActiveTimeoutMs() {
        return pollImageActiveTimeoutMs;
    }

    public void setPollImageActiveTimeoutMs(long pollImageActiveTimeoutMs) {
        this.pollImageActiveTimeoutMs = pollImageActiveTimeoutMs;
    }

    public long getPollIntervalMs() {
        return pollIntervalMs;
    }

    public void setPollIntervalMs(long pollIntervalMs) {
        this.pollIntervalMs = pollIntervalMs;
    }

    public long getPollMaxIntervalMs() {
        return pollMaxIntervalMs;
    }

    public void setPollMaxIntervalMs(long pollMaxIntervalMs) {
        this.pollMaxIntervalMs = pollMaxIntervalMs;
    }

    public void validate() {
        validateBearer();
        validatePrivateAsset();
    }

    public void validateBearer() {
        if (isBlank(seedance2BaseUrl) || isBlank(seedance2BearerToken)) {
            throw BusinessException.error("portable 配置无效：${API_KEY:please-set-me} / bearer-token 不能为空");
        }
    }

    public void validatePrivateAsset() {
        if (isBlank(privateAssetAccessKey) || isBlank(privateAssetSecretKey)) {
            throw BusinessException.error("portable 配置无效：私域素材 AK/SK 不能为空");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
