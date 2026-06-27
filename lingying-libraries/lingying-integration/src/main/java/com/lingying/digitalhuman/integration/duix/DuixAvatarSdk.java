package com.lingying.digitalhuman.integration.duix;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import okhttp3.HttpUrl;
import okhttp3.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Duix.Avatar 数字人 API 网关调用工具类 (v1.1.0)
 * 已适配最新 API 文档，支持独立的音色训练、模型训练、文案直出视频等。
 * 业务层请使用 {@link com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade}。
 */
public class DuixAvatarSdk {

    private static final Logger log = LoggerFactory.getLogger(DuixAvatarSdk.class);
    private static final int POLL_RESPONSE_LOG_MAX_LEN = 2048;

    private final String apiUrl;
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;

    /**
     * 初始化 Duix API SDK
     *
     * @param apiUrl API 网关基础地址
     * @param apiKey 请求鉴权 Key (X-API-Key)
     */
    public DuixAvatarSdk(String apiUrl, String apiKey) {
        this.apiUrl = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;

        this.httpClient = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request original = chain.request();
                    Request request = original.newBuilder()
                            .header("X-API-Key", apiKey)
                            .header("Content-Type", "application/json")
                            .method(original.method(), original.body())
                            .build();
                    return chain.proceed(request);
                })
                .connectTimeout(15, TimeUnit.SECONDS) // 连接超时保持 15 秒
                .readTimeout(10, TimeUnit.MINUTES)    // 读取超时调整为 10 分钟
                .writeTimeout(10, TimeUnit.MINUTES)   // 写入超时调整为 10 分钟
                .build();

        this.objectMapper = new ObjectMapper()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    // ==========================================
    // 1. 系统与监控
    // ==========================================

    /**
     * 系统健康检查
     */
    public ApiResponse<HealthData> healthCheck() throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/health").get().build();
        return execute(request, new TypeReference<ApiResponse<HealthData>>() {
        });
    }

    // ==========================================
    // 2. 音色管理 (Voice)
    // ==========================================

    /**
     * 训练音色（上传原音）
     * POST /api/audio/train-voice
     * 上传音频文件URL，训练音色特征
     */
    public ApiResponse<TrainVoiceData> trainVoice(TrainVoiceRequest req) throws IOException {
        Request request = buildPostRequest("/api/audio/train-voice", req);
        return execute(request, new TypeReference<ApiResponse<TrainVoiceData>>() {
        });
    }

    /**
     * 删除音色
     * DELETE /api/audio/train-voice/{voice_id}
     *
     * @param voiceId 音色唯一标识
     */
    public ApiResponse<Object> deleteVoice(String voiceId) throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/audio/train-voice/" + voiceId).delete().build();
        return execute(request, new TypeReference<ApiResponse<Object>>() {
        });
    }

    // ==========================================
    // 3. 数字人管理 (Model)
    // ==========================================

    /**
     * 训练数字人（自动提取音色）
     * POST /api/model/train
     * 上传训练视频，提取音色，创建数字人
     */
    public ApiResponse<TrainModelData> trainModel(TrainModelRequest req) throws IOException {
        Request request = buildPostRequest("/api/model/train", req);
        return execute(request, new TypeReference<ApiResponse<TrainModelData>>() {
        });
    }

    /**
     * 查询数字人列表
     * GET /api/model/list
     */
    public ApiResponse<List<ModelInfo>> listModels() throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/model/list").get().build();
        return execute(request, new TypeReference<ApiResponse<List<ModelInfo>>>() {
        });
    }

    /**
     * 查询数字人详情
     * GET /api/model/{id}
     *
     * @param id 数字人模型ID
     */
    public ApiResponse<Map<String, Object>> getModelInfo(String id) throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/model/" + id).get().build();
        return execute(request, new TypeReference<ApiResponse<Map<String, Object>>>() {
        });
    }

    /**
     * 删除数字人
     * DELETE /api/model/{id}
     */
    public ApiResponse<Object> deleteModel(String id) throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/model/" + id).delete().build();
        return execute(request, new TypeReference<ApiResponse<Object>>() {
        });
    }

    // ==========================================
    // 4. 音频生成与管理 (Audio)
    // ==========================================

    /**
     * 生成音频（合成音频）
     * POST /api/audio/generate
     * 使用音色ID生成音频
     */
    public ApiResponse<GenerateAudioData> generateAudio(GenerateAudioRequest req) throws IOException {
        Request request = buildPostRequest("/api/audio/generate", req);
        return execute(request, new TypeReference<ApiResponse<GenerateAudioData>>() {
        });
    }

    // ==========================================
    // 5. 视频生成与管理 (Video & Task)
    // ==========================================

    /**
     * 快速生成视频 (直接传入 text 文案)
     * POST /api/video/generate
     * 用数字人音色生成音频，合成口播视频
     */
    public ApiResponse<GenerateVideoData> fastGenerateVideo(FastGenerateVideoRequest req) throws IOException {
        Request request = buildPostRequest("/api/video/generate", req);
        return execute(request, new TypeReference<ApiResponse<GenerateVideoData>>() {
        });
    }

    /**
     * 常规生成视频 (直接传入 text 文案)
     * POST /api/video/generate
     * 用数字人音色生成音频，合成口播视频
     */
    public ApiResponse<GenerateVideoData> generateVideo(GenerateVideoRequest req) throws IOException {
        Request request = buildPostRequest("/api/video/generate-full", req);
        return execute(request, new TypeReference<ApiResponse<GenerateVideoData>>() {
        });
    }

    /**
     * 试听音频（文本模式）
     * POST /api/video/preview-audio
     */
    public ApiResponse<PreviewAudioData> previewAudio(PreviewAudioRequest req) throws IOException {
        Request request = buildPostRequest("/api/video/preview-audio", req);
        return execute(request, new TypeReference<ApiResponse<PreviewAudioData>>() {
        });
    }

    /**
     * 查询视频列表
     * GET /api/video/list
     */
    public ApiResponse<List<Map<String, Object>>> listVideos() throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/video/list").get().build();
        return execute(request, new TypeReference<ApiResponse<List<Map<String, Object>>>>() {
        });
    }

    /**
     * 查询单个视频
     * GET /api/video/{id}
     */
    public ApiResponse<Map<String, Object>> getVideoInfo(String id) throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/video/" + id).get().build();
        return execute(request, new TypeReference<ApiResponse<Map<String, Object>>>() {
        });
    }

    /**
     * 删除视频
     * DELETE /api/video/{id}
     */
    public ApiResponse<Object> deleteVideo(String id) throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/video/" + id).delete().build();
        return execute(request, new TypeReference<ApiResponse<Object>>() {
        });
    }

    /**
     * 查询任务状态
     * GET /api/task/{code}/status
     *
     * @param taskCode 任务码
     */
    public ApiResponse<TaskStatusPollData> getTaskStatus(String taskCode) throws IOException {
        Request request = new Request.Builder().url(apiUrl + "/api/task/" + taskCode + "/status").get().build();
        return execute(request, new TypeReference<ApiResponse<TaskStatusPollData>>() {
        });
    }

    private Request buildPostRequest(String path, Object bodyObj) throws IOException {
        String json = objectMapper.writeValueAsString(bodyObj);
        RequestBody body = RequestBody.create(json, MediaType.parse("application/json"));
        return new Request.Builder().url(apiUrl + path).post(body).build();
    }

    private <T> T execute(Request request, TypeReference<T> typeReference) throws IOException {
        HttpUrl httpUrl = request.url();
        boolean pollDiagnostic = isPollDiagnosticRequest(httpUrl);
        if (pollDiagnostic) {
            log.info("[Duix API] 轮询请求 method={} path={} query={}",
                    request.method(), httpUrl.encodedPath(), blankToDash(httpUrl.query()));
        }
        try (Response response = httpClient.newCall(request).execute()) {
            String respBody = response.body() != null ? response.body().string() : "";
            if (pollDiagnostic) {
                log.info("[Duix API] 轮询响应 method={} path={} httpCode={} body={}",
                        request.method(), httpUrl.encodedPath(), response.code(),
                        truncateForPollLog(respBody));
            }
            if (respBody == null || respBody.isBlank()) {
                if (!response.isSuccessful()) {
                    throw new IOException("Duix API HTTP Error: " + response.code() + " - empty body");
                }
                throw new IOException("Duix API empty response body");
            }
            try {
                T parsed = objectMapper.readValue(respBody, typeReference);
                // HTTP 非 2xx 但 body 为标准 ApiResponse 时，交给调用方按 code/message 判定业务失败
                if (!response.isSuccessful()) {
                    return parsed;
                }
                return parsed;
            } catch (IOException ioEx) {
                throw ioEx;
            } catch (Exception parseEx) {
                if (!response.isSuccessful()) {
                    throw new IOException("Duix API HTTP Error: " + response.code() + " - " + respBody, parseEx);
                }
                throw new IOException("Duix API response parse error: " + parseEx.getMessage(), parseEx);
            }
        }
    }

    /** 任务状态 / 单视频查询：输出原始 HTTP 报文便于排查 Duix 含糊响应。 */
    private static boolean isPollDiagnosticRequest(HttpUrl url) {
        if (url == null) {
            return false;
        }
        String path = url.encodedPath();
        if (path == null || path.isBlank()) {
            return false;
        }
        if (path.contains("/api/task/") && path.endsWith("/status")) {
            return true;
        }
        return path.contains("/api/video/") && !path.endsWith("/list");
    }

    private static String blankToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private static String truncateForPollLog(String body) {
        if (body == null) {
            return "null";
        }
        if (body.length() <= POLL_RESPONSE_LOG_MAX_LEN) {
            return body;
        }
        return body.substring(0, POLL_RESPONSE_LOG_MAX_LEN) + "...(truncated)";
    }

    // ==========================================
    // 数据模型类 (DTO)
    // ==========================================

    @Data
    public static class ApiResponse<T> {
        /**
         * 状态码，0表示成功
         */
        private int code;
        /**
         * 状态描述
         */
        private String message;
        /**
         * 业务数据
         */
        private T data;

        public boolean isSuccess() {
            return code == 0;
        }
    }

    @Data
    public static class HealthData {
        private String status;
        private long timestamp;
    }

    // --- 音色训练相关 ---

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrainVoiceRequest {
        /**
         * 录音文件的OSS URL（WAV/MP3格式，1-3分钟）
         */
        @JsonProperty("audio_url")
        private String audioUrl;
    }

    @Data
    public static class TrainVoiceData {
        /**
         * 音色唯一标识，后续生成音频使用
         */
        @JsonProperty("voice_id")
        private String voiceId;
    }

    // --- 模型训练相关 ---

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrainModelRequest {
        /**
         * 训练视频OSS地址，MP4格式，1-3分钟
         */
        @JsonProperty("video_url")
        private String videoUrl;
        /**
         * 数字人名称，默认"数字人_时间戳"
         */
        @JsonProperty("model_name")
        private String modelName;
    }

    @Data
    public static class TrainModelData {
        /**
         * 数字人模型ID，后续生成视频使用
         */
        @JsonProperty("model_id")
        private String modelId;
        /**
         * 音色ID，用于语音合成
         */
        @JsonProperty("voice_id")
        private String voiceId;
        /**
         * 训练视频OSS地址
         */
        @JsonProperty("oss_video_url")
        private String ossVideoUrl;
        /**
         * 提取的音频OSS地址
         */
        @JsonProperty("oss_audio_url")
        private String ossAudioUrl;
    }

    @Data
    public static class ModelInfo {
        /**
         * 数字人模型ID
         */
        private String id;
        /**
         * 数字人名称
         */
        @JsonProperty("modelName")
        private String modelName;
        /**
         * 音色ID
         */
        @JsonProperty("voiceId")
        private String voiceId;
        /**
         * 训练视频OSS地址
         */
        @JsonProperty("ossVideoUrl")
        private String ossVideoUrl;
        /**
         * 创建时间戳
         */
        @JsonProperty("createdAt")
        private long createdAt;
    }

    // --- 音频合成相关 ---

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GenerateAudioRequest {
        /**
         * 参考音频 URL（优先使用，替代音色 ID）
         */
        @JsonProperty("reference_audio_url")
        private String referenceAudioUrl;

        /**
         * 音色ID（legacy，新流程请使用 reference_audio_url）
         */
        @JsonProperty("voice_id")
        private String voiceId;

        /**
         * 文案内容，最多4000字
         */
        private String text;

        /**
         * 回调地址，异步通知结果
         */
        @JsonProperty("callback_url")
        private String callbackUrl;
    }

    @Data
    public static class GenerateAudioData {
        /**
         * 音频任务ID
         */
        @JsonProperty("audio_id")
        private String audioId;
        /**
         * 任务状态：processing
         */
        private String status;
    }

    // --- 视频合成相关 ---

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FastGenerateVideoRequest {
        /**
         * 数字人模型ID
         */
        @JsonProperty("model_id")
        private String modelId;
        /**
         * 音频URL
         */
        @JsonProperty("audio_url")
        private String audioUrl;

        /**
         * 口播文案，最多4000字
         */
        private String text;

        /**
         * 回调地址，异步通知结果
         */
        @JsonProperty("callback_url")
        private String callbackUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class GenerateVideoRequest {
        /**
         * 数字人模型ID
         */
        @JsonProperty("model_id")
        private String modelId;
        /**
         * 音频url
         */
        @JsonProperty("reference_audio_url")
        private String referenceAudioUrl;

        /**
         * 口播文案，最多4000字
         */
        private String text;

        /**
         * 语速（语速系数：>1.0 加速，<1.0 减速）
         */
        private String speed;

        /**
         * 情感基调
         */
        private String instruct;

        /**
         * 回调地址，异步通知结果
         */
        @JsonProperty("callback_url")
        private String callbackUrl;
    }

    @Data
    public static class GenerateVideoData {
        /**
         * 视频任务ID
         */
        @JsonProperty("video_id")
        private String videoId;
        /**
         * 任务码，用于查询状态
         */
        @JsonProperty("task_code")
        private String taskCode;
        /**
         * 任务状态：pending/processing/completed/failed
         */
        private String status;
        /**
         * 生成的音频OSS地址
         */
        @JsonProperty("audio_url")
        private String audioUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PreviewAudioRequest {
        /**
         * 数字人模型ID
         */
        @JsonProperty("model_id")
        private String modelId;
        /**
         * 试听文案
         */
        private String text;
    }

    @Data
    public static class PreviewAudioData {
        @JsonProperty("audio_url")
        private String audioUrl;
        @JsonProperty("audio_file")
        private String audioFile;
        @JsonProperty("is_oss")
        private boolean isOss;
    }

  /**
     * Duix 任务状态轮询 data 节点（扁平结构，status 可为字符串 completed 或数值 0-3）。
     */
    @Data
    public static class TaskStatusPollData {
        /** 状态：completed / processing / failed，或数值 0-3（旧版） */
        private Object status;
        private int progress;
        private String msg;
        @JsonProperty("video_id")
        private String videoId;
        @JsonProperty("video_url")
        private String videoUrl;
        @JsonProperty("task_code")
        private String taskCode;
    }

    @Data
    public static class TaskStatusWrapper {
        private int code;
        private TaskStatus data;
    }

    @Data
    public static class TaskStatus {
        /**
         * 状态：1-处理中，2-完成，3-失败
         */
        private int status;
        /**
         * 进度百分比
         */
        private int progress;
        /**
         * 状态描述
         */
        private String msg;

        public boolean isCompleted() {
            return status == 2;
        }

        public boolean isFailed() {
            return status == 3;
        }
    }
}