package com.lingying.digitalhuman.integration.volcengine.portable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 真人参考图 → Seedance 2.0 视频的便携封装（拷贝整个 {@code com.seedance.temp.portable.realpersonvideo} 包即可）。
 *
 * <p>流程：公网图片 URL → 私域 {@code CreateAsset} → 轮询 {@code GetAsset}=Active → 得到 {@code asset://...}
 * → 组装 {@code content}（{@code reference_image}）→ POST 方舟 {@code /contents/generations/tasks}。</p>
 *
 * <p><b>支持真人照片</b>：用户提供真人图的 http(s) 公网地址（先上传到你方 OSS/MinIO），
 * 本类会先登记为私域 {@code asset://} 再生成视频，避免把裸公网真人链直接交给 Seedance 2.0 触发风控。</p>
 *
 * <p>依赖：Jackson（{@code com.fasterxml.jackson.databind}）、SLF4J。</p>
 *
 * <p>用法示例：</p>
 * <pre>{@code
 * PortableRealPersonVideoConfig cfg = new PortableRealPersonVideoConfig();
 * cfg.setSeedance2BearerToken("ark-xxx");
 * cfg.setPrivateAssetAccessKey("AK...");
 * cfg.setPrivateAssetSecretKey("SK...");
 * PortableRealPersonImageToVideoService svc = new PortableRealPersonImageToVideoService(cfg);
 *
 * // publicImageUrl 须先上传到 OSS/MinIO 等，保证火山私域 CreateAsset 能拉取
 * PortableSubmitResult r = svc.submitRealPersonReferenceVideo(
 *         "user-1001",
 *         "https://your-cdn.com/photo.jpg",
 *         "人物站在街头，镜头缓缓推进",
 *         null);
 * String taskId = r.getTaskId();
 * String statusJson = svc.getTask(taskId);
 * String videoUrl = PortableRealPersonImageToVideoService.extractVideoUrl(statusJson);
 * }</pre>
 */
public class PortableRealPersonImageToVideoService {

    private static final Logger log = LoggerFactory.getLogger(PortableRealPersonImageToVideoService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PortableRealPersonVideoConfig config;
    private final PortableVolcPrivateAssetClient assetClient;
    private final Object groupCreateLock = new Object();
    private final ConcurrentHashMap<String, String> groupIdByUserKey = new ConcurrentHashMap<String, String>();

    public PortableRealPersonImageToVideoService(PortableRealPersonVideoConfig config) {
        this.config = Objects.requireNonNull(config, "config");
        config.validatePrivateAsset();
        this.assetClient = new PortableVolcPrivateAssetClient(config);
    }

    /**
     * 一步完成：解析/创建素材组 → 私域入库图片 → 提交 Seedance2 参考图生视频任务。
     *
     * @param userKey        业务侧用户标识，用于复用私域素材组（若配置了固定 groupId 则忽略）
     * @param publicImageUrl 用户上传后、方舟可访问的 http(s) 图片地址
     * @param prompt         视频提示词，可为空串
     * @param options        时长/画幅等，传 null 使用默认
     */
    public PortableSubmitResult submitRealPersonReferenceVideo(String userKey,
                                                               String publicImageUrl,
                                                               String prompt) throws Exception {
        return submitRealPersonReferenceVideo(userKey, publicImageUrl, prompt, null);
    }

    public PortableSubmitResult submitRealPersonReferenceVideo(String userKey,
                                                               String publicImageUrl,
                                                               String prompt,
                                                               PortableVideoOptions options) throws Exception {
        List<String> urls = new ArrayList<>();
        urls.add(publicImageUrl);
        return submitRealPersonReferenceVideo(userKey, urls, prompt, options);
    }

    /**
     * 多张真人参考图提交 Seedance 任务（首张为主参考，其余为额外 reference_image）。
     */
    public PortableSubmitResult submitRealPersonReferenceVideo(String userKey,
                                                               List<String> publicImageUrls,
                                                               String prompt,
                                                               PortableVideoOptions options) throws Exception {
        List<String> normalizedUrls = normalizePublicImageUrls(publicImageUrls);
        if (normalizedUrls.isEmpty()) {
            throw BusinessException.error("参考图片 URL 不能为空");
        }
        long flowStartMs = System.currentTimeMillis();
        log.info("PortableRealPerson 提交图生视频开始 userKey={}, imageCount={}, promptLen={}",
                userKey, normalizedUrls.size(), prompt == null ? 0 : prompt.length());

        String groupId = resolveGroupId(userKey);
        log.info("PortableRealPerson 私域素材组 groupId={}", groupId);

        List<String> assetUris = importImagesToAssetUris(userKey, normalizedUrls, groupId);
        log.info("PortableRealPerson 全部参考图入库完成, 耗时Ms={}", System.currentTimeMillis() - flowStartMs);

        String body = buildCreateTaskBody(prompt, assetUris, options);
        String endpoint = trimTrailingSlash(config.getSeedance2BaseUrl()) + "/contents/generations/tasks";
        PortableVideoOptions o = options == null ? new PortableVideoOptions() : options;
        log.info("PortableRealPerson 提交 Seedance 任务 POST {}, model={}, durationSec={}, connectTimeoutMs={}, readTimeoutMs={}",
                endpoint,
                isBlank(o.getModel()) ? config.getSeedance2Model() : o.getModel(),
                o.getDurationSeconds() > 0 ? o.getDurationSeconds() : 5,
                config.getSeedance2ConnectTimeoutMs(),
                config.getSeedance2ReadTimeoutMs());
        String raw = PortableArkHttpSupport.postJsonBearer(endpoint, body, config.getSeedance2BearerToken().trim(),
                config.getSeedance2ConnectTimeoutMs(), config.getSeedance2ReadTimeoutMs());
        String taskId = extractTaskId(raw);
        log.info("PortableRealPerson 提交 Seedance 任务完成 taskId={}, 总耗时Ms={}",
                taskId, System.currentTimeMillis() - flowStartMs);
        return new PortableSubmitResult(taskId, raw);
    }

    /**
     * 查询 Seedance 2.0 任务状态（GET {@code /contents/generations/tasks/{id}}）。
     */
    public String getTask(String taskId) {
        if (isBlank(taskId)) {
            throw BusinessException.error("taskId 不能为空");
        }
        String endpoint = trimTrailingSlash(config.getSeedance2BaseUrl())
                + "/contents/generations/tasks/" + taskId.trim();
        int maxAttempts = 3;
        BusinessException lastError = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return PortableArkHttpSupport.getJsonBearer(endpoint, config.getSeedance2BearerToken().trim(),
                        config.getSeedance2ConnectTimeoutMs(), config.getSeedance2ReadTimeoutMs());
            } catch (BusinessException e) {
                lastError = e;
                if (!PortableArkHttpSupport.isTransientNetworkError(e) || attempt >= maxAttempts) {
                    throw e;
                }
                long sleepMs = 2000L * attempt;
                log.warn("PortableRealPerson 查询任务网络抖动 taskId={}, attempt={}/{}, {}ms 后重试: {}",
                        taskId, attempt, maxAttempts, sleepMs, e.getMessage());
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw BusinessException.error("查询视频任务被中断");
                }
            }
        }
        throw lastError != null ? lastError : BusinessException.error("查询视频任务失败");
    }

    /**
     * 从查询/回调 JSON 中提取成片地址（{@code content.video_url}）。
     */
    public static String extractVideoUrl(String taskQueryJson) {
        if (isBlank(taskQueryJson)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(taskQueryJson);
            String url = root.path("content").path("video_url").asText("");
            if (!url.isEmpty()) {
                return url;
            }
            JsonNode data = root.path("data");
            if (data != null && data.isObject()) {
                url = data.path("content").path("video_url").asText("");
                if (!url.isEmpty()) {
                    return url;
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 从查询 JSON 中提取任务状态（{@code status}）。
     */
    public static String extractTaskStatus(String taskQueryJson) {
        if (isBlank(taskQueryJson)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(taskQueryJson);
            String status = root.path("status").asText("");
            if (!status.isEmpty()) {
                return status;
            }
            JsonNode data = root.path("data");
            if (data != null && data.isObject()) {
                status = data.path("status").asText("");
                if (!status.isEmpty()) {
                    return status;
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 按 userKey 自动解析/创建素材组，再把公网图转为 {@code asset://}。
     */
    public String importHttpImageToAssetUriByUser(String publicImageUrl, String userKey) throws Exception {
        return importHttpImageToAssetUri(publicImageUrl, resolveGroupId(userKey));
    }

    /**
     * 仅把公网图转为 {@code asset://}（已 Active），便于自行组装请求体。
     *
     * @param groupId 私域素材组 ID（可先 {@link #resolveGroupIdForUser(String)} 获取）
     */
    public String importHttpImageToAssetUri(String publicImageUrl, String groupId) throws Exception {
        if (isBlank(publicImageUrl) || !(publicImageUrl.trim().toLowerCase().startsWith("http://")
                || publicImageUrl.trim().toLowerCase().startsWith("https://"))) {
            throw BusinessException.error("图片须为 http(s) 公网可访问 URL");
        }
        if (isBlank(groupId)) {
            throw BusinessException.error("groupId 不能为空");
        }
        String trimmedUrl = publicImageUrl.trim();
        String project = config.getPrivateAssetProjectName();
        log.info("PortableRealPerson CreateAsset 开始 groupId={}, imageUrl={}", groupId, abbreviateUrl(trimmedUrl));
        JsonNode createResp = assetClient.createAsset(groupId.trim(), trimmedUrl, "Image", project);
        String assetId = PortableVolcPrivateAssetClient.readText(createResp, "Result", "Id");
        if (isBlank(assetId)) {
            assetId = PortableVolcPrivateAssetClient.readText(createResp, "Id");
        }
        if (isBlank(assetId)) {
            throw BusinessException.error("CreateAsset 未返回 Id: " + createResp);
        }
        log.info("PortableRealPerson CreateAsset 已返回 assetId={}，开始轮询 Active", assetId);
        waitImageAssetActive(assetId.trim(), project);
        return "asset://" + assetId.trim();
    }

    private void waitImageAssetActive(String assetId, String projectName) throws Exception {
        long waitStartMs = System.currentTimeMillis();
        long deadline = System.currentTimeMillis() + Math.max(5000L, config.getPollImageActiveTimeoutMs());
        ExponentialBackoff backoff = new ExponentialBackoff(config.getPollIntervalMs(), config.getPollMaxIntervalMs(), 1.6d);
        int pollRound = 0;
        while (System.currentTimeMillis() < deadline) {
            pollRound++;
            JsonNode getResp = assetClient.getAsset(assetId, projectName);
            String status = PortableVolcPrivateAssetClient.readText(getResp, "Result", "Status");
            if (isBlank(status)) {
                status = PortableVolcPrivateAssetClient.readText(getResp, "Status");
            }
            log.info("PortableRealPerson GetAsset 轮询 assetId={}, round={}, status={}, elapsedMs={}",
                    assetId, pollRound, status, System.currentTimeMillis() - waitStartMs);
            if ("Active".equalsIgnoreCase(status)) {
                log.info("PortableRealPerson 素材 Active assetId={}, 轮询耗时Ms={}",
                        assetId, System.currentTimeMillis() - waitStartMs);
                return;
            }
            if ("Failed".equalsIgnoreCase(status)) {
                String err = PortableVolcPrivateAssetClient.readText(getResp, "Result", "Error");
                if (isBlank(err)) {
                    err = PortableVolcPrivateAssetClient.readText(getResp, "Error");
                }
                throw BusinessException.error("素材入库失败: " + (isBlank(err) ? assetId : err));
            }
            Thread.sleep(backoff.nextInterval());
        }
        throw BusinessException.error("等待素材 Active 超时 assetId=" + assetId);
    }

    /**
     * 解析或创建该用户对应的私域素材组 ID。
     */
    public String resolveGroupIdForUser(String userKey) throws Exception {
        return resolveGroupId(userKey);
    }

    private List<String> importImagesToAssetUris(String userKey, List<String> normalizedUrls, String groupId)
            throws Exception {
        try {
            return doImportImagesToAssetUris(normalizedUrls, groupId);
        } catch (BusinessException e) {
            if (!isAssetGroupNotFound(e)) {
                throw e;
            }
            if (!isBlank(config.getPrivateAssetFixedGroupId())) {
                throw BusinessException.error(
                        "Ark 私域素材组不存在: " + groupId
                                + "，请检查 integration.doubao.portable.private-asset.fixed-group-id 或在控制台重建该组");
            }
            log.warn("PortableRealPerson 素材组已失效 groupId={}, userKey={}, 将重建并重试", groupId, userKey);
            groupIdByUserKey.remove(userKey);
            String newGroupId = resolveGroupId(userKey);
            log.info("PortableRealPerson 已重建素材组 newGroupId={}", newGroupId);
            return doImportImagesToAssetUris(normalizedUrls, newGroupId);
        }
    }

    private List<String> doImportImagesToAssetUris(List<String> normalizedUrls, String groupId) throws Exception {
        List<String> assetUris = new ArrayList<>();
        for (int i = 0; i < normalizedUrls.size(); i++) {
            String url = normalizedUrls.get(i);
            String assetUri = importHttpImageToAssetUri(url, groupId);
            assetUris.add(assetUri);
            log.info("PortableRealPerson 私域图片入库 {}/{} assetUri={}", i + 1, normalizedUrls.size(), assetUri);
        }
        return assetUris;
    }

    private static boolean isAssetGroupNotFound(BusinessException e) {
        if (e == null || isBlank(e.getMessage())) {
            return false;
        }
        String msg = e.getMessage();
        return msg.contains("NotFound.group_id") || msg.contains("asset_group") && msg.contains("not found");
    }

    private String resolveGroupId(String userKey) throws Exception {
        if (!isBlank(config.getPrivateAssetFixedGroupId())) {
            return config.getPrivateAssetFixedGroupId().trim();
        }
        if (isBlank(userKey)) {
            throw BusinessException.error("未配置 privateAssetFixedGroupId 时 userKey 不能为空");
        }
        String cached = groupIdByUserKey.get(userKey);
        if (cached != null) {
            return cached;
        }
        synchronized (groupCreateLock) {
            cached = groupIdByUserKey.get(userKey);
            if (cached != null) {
                return cached;
            }
            String name = (isBlank(config.getGroupNamePrefix()) ? "portable-user-" : config.getGroupNamePrefix().trim()) + userKey;
            String desc = (isBlank(config.getGroupDescriptionPrefix()) ? "portable-auto-group-" : config.getGroupDescriptionPrefix().trim()) + userKey;
            JsonNode resp = assetClient.createAssetGroup(name, desc, config.getPrivateAssetProjectName());
            String gid = PortableVolcPrivateAssetClient.readText(resp, "Result", "Id");
            if (isBlank(gid)) {
                gid = PortableVolcPrivateAssetClient.readText(resp, "Id");
            }
            if (isBlank(gid)) {
                throw BusinessException.error("CreateAssetGroup 未返回 Id: " + resp);
            }
            gid = gid.trim();
            groupIdByUserKey.put(userKey, gid);
            return gid;
        }
    }

    private String buildCreateTaskBody(String prompt, List<String> assetUris, PortableVideoOptions options) throws Exception {
        PortableVideoOptions o = options == null ? new PortableVideoOptions() : options;
        ObjectNode root = MAPPER.createObjectNode();
        root.put("model", isBlank(o.getModel()) ? config.getSeedance2Model() : o.getModel().trim());
        ArrayNode content = MAPPER.createArrayNode();
        if (!isBlank(prompt)) {
            ObjectNode text = MAPPER.createObjectNode();
            text.put("type", "text");
            text.put("text", prompt.trim());
            content.add(text);
        }
        for (String assetUri : assetUris) {
            ObjectNode img = MAPPER.createObjectNode();
            img.put("type", "image_url");
            ObjectNode holder = MAPPER.createObjectNode();
            holder.put("url", assetUri);
            img.set("image_url", holder);
            img.put("role", "reference_image");
            content.add(img);
        }
        root.set("content", content);
        root.put("ratio", isBlank(o.getRatio()) ? "16:9" : o.getRatio().trim());
        root.put("resolution", isBlank(o.getResolution()) ? "1080p" : o.getResolution().trim());
        int duration = o.getDurationSeconds() > 0 ? o.getDurationSeconds() : 5;
        root.put("duration", duration);
        root.put("generate_audio", o.isGenerateAudio());
        root.put("return_last_frame", o.isReturnLastFrame());
        root.put("watermark", o.isWatermark());
        if (!isBlank(o.getCallbackUrl())) {
            root.put("callback_url", o.getCallbackUrl().trim());
        }
        return MAPPER.writeValueAsString(root);
    }

    public static String extractTaskId(String responseJson) {
        if (isBlank(responseJson)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(responseJson);
            String topId = root.path("id").asText("");
            if (!topId.isEmpty()) {
                return topId;
            }
            JsonNode data = root.path("data");
            if (data != null && data.isObject()) {
                String dataId = data.path("id").asText("");
                if (!dataId.isEmpty()) {
                    return dataId;
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String value = url.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static List<String> normalizePublicImageUrls(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return List.of();
        }
        Set<String> ordered = new LinkedHashSet<>();
        for (String url : urls) {
            if (isBlank(url)) {
                continue;
            }
            String trimmed = url.trim();
            if (!(trimmed.toLowerCase().startsWith("http://") || trimmed.toLowerCase().startsWith("https://"))) {
                throw BusinessException.error("图片须为 http(s) 公网可访问 URL: " + abbreviateUrl(trimmed));
            }
            ordered.add(trimmed);
        }
        return new ArrayList<>(ordered);
    }

    private static String abbreviateUrl(String url) {
        if (url == null) {
            return "";
        }
        String t = url.trim();
        if (t.length() <= 120) {
            return t;
        }
        return t.substring(0, 60) + "..." + t.substring(t.length() - 40);
    }

    /**
     * 与私域轮询相同的指数退避（本包内嵌，避免依赖 seedance2.asset）。
     */
    private static final class ExponentialBackoff {
        private final long maxIntervalMs;
        private final double factor;
        private long currentIntervalMs;

        ExponentialBackoff(long initialIntervalMs, long maxIntervalMs, double factor) {
            this.currentIntervalMs = Math.max(1000L, initialIntervalMs);
            this.maxIntervalMs = Math.max(this.currentIntervalMs, maxIntervalMs);
            this.factor = factor <= 1d ? 1.6d : factor;
        }

        long nextInterval() {
            long value = currentIntervalMs;
            long next = (long) (currentIntervalMs * factor);
            currentIntervalMs = Math.min(maxIntervalMs, next);
            return value;
        }
    }

    /**
     * 创建任务的可选参数。
     */
    public static class PortableVideoOptions {
        private String model;
        private String ratio = "16:9";
        private String resolution = "1080p";
        private int durationSeconds = 5;
        private boolean generateAudio = true;
        private boolean returnLastFrame = true;
        private boolean watermark = false;
        private String callbackUrl;

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getRatio() {
            return ratio;
        }

        public void setRatio(String ratio) {
            this.ratio = ratio;
        }

        public String getResolution() {
            return resolution;
        }

        public void setResolution(String resolution) {
            this.resolution = resolution;
        }

        public int getDurationSeconds() {
            return durationSeconds;
        }

        public void setDurationSeconds(int durationSeconds) {
            this.durationSeconds = durationSeconds;
        }

        public boolean isGenerateAudio() {
            return generateAudio;
        }

        public void setGenerateAudio(boolean generateAudio) {
            this.generateAudio = generateAudio;
        }

        public boolean isReturnLastFrame() {
            return returnLastFrame;
        }

        public void setReturnLastFrame(boolean returnLastFrame) {
            this.returnLastFrame = returnLastFrame;
        }

        public boolean isWatermark() {
            return watermark;
        }

        public void setWatermark(boolean watermark) {
            this.watermark = watermark;
        }

        public String getCallbackUrl() {
            return callbackUrl;
        }

        public void setCallbackUrl(String callbackUrl) {
            this.callbackUrl = callbackUrl;
        }
    }

    /**
     * {@link #submitRealPersonReferenceVideo} 的返回。
     */
    public static class PortableSubmitResult {
        private final String taskId;
        private final String rawResponseJson;

        public PortableSubmitResult(String taskId, String rawResponseJson) {
            this.taskId = taskId;
            this.rawResponseJson = rawResponseJson;
        }

        public String getTaskId() {
            return taskId;
        }

        public String getRawResponseJson() {
            return rawResponseJson;
        }
    }
}
