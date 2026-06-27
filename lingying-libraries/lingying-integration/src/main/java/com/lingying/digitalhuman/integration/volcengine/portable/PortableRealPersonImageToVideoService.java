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
 * ???????? ??Seedance 2.0 ?????????????????? {@code com.seedance.temp.portable.realpersonvideo} ????????
 *
 * <p>???????????URL ????? {@code CreateAsset} ????? {@code GetAsset}=Active ????? {@code asset://...}
 * ????? {@code content}??@code reference_image}??? POST ??? {@code /contents/generations/tasks}??/p>
 *
 * <p><b>?????????</b>??????????????http(s) ?????????????????OSS/MinIO???
 * ??????????????{@code asset://} ?????????????????????????????Seedance 2.0 ????????/p>
 *
 * <p>?????ackson??@code com.fasterxml.jackson.databind}????LF4J??/p>
 *
 * <p>????????/p>
 * <pre>{@code
 * PortableRealPersonVideoConfig cfg = new PortableRealPersonVideoConfig();
 * cfg.setSeedance2BearerToken("ark-xxx");
 * cfg.setPrivateAssetAccessKey("AK...");
 * cfg.setPrivateAssetSecretKey("SK...");
 * PortableRealPersonImageToVideoService svc = new PortableRealPersonImageToVideoService(cfg);
 *
 * // publicImageUrl ????????OSS/MinIO ???????????? CreateAsset ?????
 * PortableSubmitResult r = svc.submitRealPersonReferenceVideo(
 *         "user-1001",
 *         "https://your-cdn.com/photo.jpg",
 *         "????????????????????,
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
     * ???????????/??????????????????? ????? Seedance2 ???????????????
     *
     * @param userKey        ???????????????????????????????????? groupId ??????
     * @param publicImageUrl ???????????????????http(s) ??????
     * @param prompt         ???????????????
     * @param options        ???/????????null ??????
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
     * ?????????????? Seedance ???????????????????????reference_image????
     */
    public PortableSubmitResult submitRealPersonReferenceVideo(String userKey,
                                                               List<String> publicImageUrls,
                                                               String prompt,
                                                               PortableVideoOptions options) throws Exception {
        List<String> normalizedUrls = normalizePublicImageUrls(publicImageUrls);
        if (normalizedUrls.isEmpty()) {
            throw BusinessException.error("???????URL ??????");
        }
        long flowStartMs = System.currentTimeMillis();
        log.info("PortableRealPerson ?????????????userKey={}, imageCount={}, promptLen={}",
                userKey, normalizedUrls.size(), prompt == null ? 0 : prompt.length());

        String groupId = resolveGroupId(userKey);
        log.info("PortableRealPerson ????????groupId={}", groupId);

        List<String> assetUris = importImagesToAssetUris(userKey, normalizedUrls, groupId);
        log.info("PortableRealPerson ??????????????, ???Ms={}", System.currentTimeMillis() - flowStartMs);

        String body = buildCreateTaskBody(prompt, assetUris, options);
        String endpoint = trimTrailingSlash(config.getSeedance2BaseUrl()) + "/contents/generations/tasks";
        PortableVideoOptions o = options == null ? new PortableVideoOptions() : options;
        log.info("PortableRealPerson ??? Seedance ??? POST {}, model={}, durationSec={}, connectTimeoutMs={}, readTimeoutMs={}",
                endpoint,
                isBlank(o.getModel()) ? config.getSeedance2Model() : o.getModel(),
                o.getDurationSeconds() > 0 ? o.getDurationSeconds() : 5,
                config.getSeedance2ConnectTimeoutMs(),
                config.getSeedance2ReadTimeoutMs());
        String raw = PortableArkHttpSupport.postJsonBearer(endpoint, body, config.getSeedance2BearerToken().trim(),
                config.getSeedance2ConnectTimeoutMs(), config.getSeedance2ReadTimeoutMs());
        String taskId = extractTaskId(raw);
        log.info("PortableRealPerson ??? Seedance ?????? taskId={}, ?????Ms={}",
                taskId, System.currentTimeMillis() - flowStartMs);
        return new PortableSubmitResult(taskId, raw);
    }

    /**
     * ??? Seedance 2.0 ????????GET {@code /contents/generations/tasks/{id}}????
     */
    public String getTask(String taskId) {
        if (isBlank(taskId)) {
            throw BusinessException.error("taskId ??????");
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
                log.warn("PortableRealPerson ???????????? taskId={}, attempt={}/{}, {}ms ????? {}",
                        taskId, attempt, maxAttempts, sleepMs, e.getMessage());
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw BusinessException.error("??????????????);
                }
            }
        }
        throw lastError != null ? lastError : BusinessException.error("????????????");
    }

    /**
     * ???????? JSON ?????????????@code content.video_url}????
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
     * ?????JSON ????????????{@code status}????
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
     * ??userKey ??????/????????????????????{@code asset://}??
     */
    public String importHttpImageToAssetUriByUser(String publicImageUrl, String userKey) throws Exception {
        return importHttpImageToAssetUri(publicImageUrl, resolveGroupId(userKey));
    }

    /**
     * ???????????{@code asset://}??? Active???????????????????
     *
     * @param groupId ????????ID?????{@link #resolveGroupIdForUser(String)} ?????
     */
    public String importHttpImageToAssetUri(String publicImageUrl, String groupId) throws Exception {
        if (isBlank(publicImageUrl) || !(publicImageUrl.trim().toLowerCase().startsWith("http://")
                || publicImageUrl.trim().toLowerCase().startsWith("https://"))) {
            throw BusinessException.error("?????? http(s) ????????URL");
        }
        if (isBlank(groupId)) {
            throw BusinessException.error("groupId ??????");
        }
        String trimmedUrl = publicImageUrl.trim();
        String project = config.getPrivateAssetProjectName();
        log.info("PortableRealPerson CreateAsset ????groupId={}, imageUrl={}", groupId, abbreviateUrl(trimmedUrl));
        JsonNode createResp = assetClient.createAsset(groupId.trim(), trimmedUrl, "Image", project);
        String assetId = PortableVolcPrivateAssetClient.readText(createResp, "Result", "Id");
        if (isBlank(assetId)) {
            assetId = PortableVolcPrivateAssetClient.readText(createResp, "Id");
        }
        if (isBlank(assetId)) {
            throw BusinessException.error("CreateAsset ?????Id: " + createResp);
        }
        log.info("PortableRealPerson CreateAsset ?????assetId={}????????Active", assetId);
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
            log.info("PortableRealPerson GetAsset ??? assetId={}, round={}, status={}, elapsedMs={}",
                    assetId, pollRound, status, System.currentTimeMillis() - waitStartMs);
            if ("Active".equalsIgnoreCase(status)) {
                log.info("PortableRealPerson ??? Active assetId={}, ??????Ms={}",
                        assetId, System.currentTimeMillis() - waitStartMs);
                return;
            }
            if ("Failed".equalsIgnoreCase(status)) {
                String err = PortableVolcPrivateAssetClient.readText(getResp, "Result", "Error");
                if (isBlank(err)) {
                    err = PortableVolcPrivateAssetClient.readText(getResp, "Error");
                }
                throw BusinessException.error("?????????: " + (isBlank(err) ? assetId : err));
            }
            Thread.sleep(backoff.nextInterval());
        }
        throw BusinessException.error("?????? Active ??? assetId=" + assetId);
    }

    /**
     * ???????????????????????? ID??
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
                        "Ark ????????????: " + groupId
                                + "???????integration.doubao.portable.private-asset.fixed-group-id ??????????????);
            }
            log.warn("PortableRealPerson ????????? groupId={}, userKey={}, ?????????", groupId, userKey);
            groupIdByUserKey.remove(userKey);
            String newGroupId = resolveGroupId(userKey);
            log.info("PortableRealPerson ????????? newGroupId={}", newGroupId);
            return doImportImagesToAssetUris(normalizedUrls, newGroupId);
        }
    }

    private List<String> doImportImagesToAssetUris(List<String> normalizedUrls, String groupId) throws Exception {
        List<String> assetUris = new ArrayList<>();
        for (int i = 0; i < normalizedUrls.size(); i++) {
            String url = normalizedUrls.get(i);
            String assetUri = importHttpImageToAssetUri(url, groupId);
            assetUris.add(assetUri);
            log.info("PortableRealPerson ????????? {}/{} assetUri={}", i + 1, normalizedUrls.size(), assetUri);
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
            throw BusinessException.error("?????privateAssetFixedGroupId ??userKey ??????");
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
                throw BusinessException.error("CreateAssetGroup ?????Id: " + resp);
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
                throw BusinessException.error("?????? http(s) ????????URL: " + abbreviateUrl(trimmed));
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
     * ??????????????????????????????????seedance2.asset????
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
     * ????????????????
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
     * {@link #submitRealPersonReferenceVideo} ???????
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
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          PortableRealPersonVideoConfig.java                                                                  0000664 0000000 0000000 00000021025 15216447363 0045454 0                                                                                                    ustar 00root                            root                            0000000 0000000 lingying-libraries/lingying-integration/src/main/java/com/li