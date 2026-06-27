package com.lingying.digitalhuman.schedule.salescreative.service;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollAsrProperties;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollFfmpegProperties;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollSpeechSegment;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollTranscriptResult;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollWordTimestamp;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollJaveFfmpegExecutor;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 口播完成后，调用豆包多模态模型对口播视频听写，获取字/词级时间戳。
 */
@Slf4j
@Service
public class SalesBrollDoubaoSpeechTranscriptService {

    @Value("${llm.doubao.api-key:}")
    private String apiKey;

    @Value("${llm.doubao.model:doubao-seed-2-0-pro-260215}")
    private String model;

    @Value("${llm.doubao.endpoint:https://ark.cn-beijing.volces.com/api/v3/chat/completions}")
    private String endpoint;

    @Resource
    private SalesBrollAsrProperties asrProperties;

    @Resource
    private SalesBrollJaveFfmpegExecutor javeFfmpegExecutor;

    @Resource
    private SalesBrollFfmpegProperties ffmpegProperties;

    @Resource
    private OssService ossService;

    /** 火山听写 API 视频文件大小上限（50 MiB），留 5 MiB 安全余量 */
    private static final long ASR_MAX_BYTES = 45L * 1024 * 1024;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 对口播视频听写，优先返回字/词级 words[]，备用 segments[]。
     */
    public SalesBrollTranscriptResult transcribeWithWords(String mainVideoUrl, String referenceScript) {
        SalesBrollTranscriptResult empty = new SalesBrollTranscriptResult();
        if (!Boolean.TRUE.equals(asrProperties.getEnabled())) {
            log.info("[销售创作台·听写] ASR 未启用 sales.broll.asr.enabled=false");
            return empty;
        }
        if (StrUtil.isBlank(apiKey)) {
            log.warn("[销售创作台·听写] llm.doubao.api-key 未配置，跳过听写");
            return empty;
        }
        if (StrUtil.isBlank(mainVideoUrl)) {
            return empty;
        }

        Path workDir = null;
        try {
            workDir = Files.createDirectories(resolveWorkRoot().resolve("asr-" + UUID.randomUUID()));
            Path localVideo = workDir.resolve("main.mp4");
            downloadToFile(mainVideoUrl, localVideo);

            // 火山多模态模型限制视频文件 <= 50 MiB，超限则用 FFmpeg 降低码率压缩
            long fileSize = Files.size(localVideo);
            boolean wasCompressed = false;
            if (fileSize > ASR_MAX_BYTES) {
                log.warn("[销售创作台·听写] 口播视频大小 {} MiB 超过限制 {} MiB，开始压缩",
                        fileSize / (1024 * 1024), ASR_MAX_BYTES / (1024 * 1024));
                Path compressed = workDir.resolve("main_compressed.mp4");
                compressVideo(localVideo, compressed);
                long compressedSize = Files.size(compressed);
                log.info("[销售创作台·听写] 压缩完成 {} MiB -> {} MiB",
                        fileSize / (1024 * 1024), compressedSize / (1024 * 1024));
                localVideo = compressed;
                wasCompressed = true;
            }

            String videoUrlForModel;
            // 压缩过的视频必须上传 OSS（原 URL 指向的是未压缩的大文件），
            // 未压缩时若已是公开 URL 则复用，否则也上传 OSS
            if (wasCompressed || !isLikelyPublicUrl(mainVideoUrl)) {
                videoUrlForModel = ossService.uploadLocalFile(localVideo, asrProperties.getOssKeyPrefix());
                log.info("[销售创作台·听写] 口播视频已上传 OSS 供模型访问");
            } else {
                videoUrlForModel = mainVideoUrl.trim();
            }

            String system = """
                    你是专业语音转写助手。用户会提供口播视频及参考文案。
                    请听写视频中的全部口播内容，并输出精确时间戳。
                    规则：
                    - 时间戳必须以视频音频为准，单位秒，保留两位小数
                    - words[] 为字或词粒度，每条含 text、startSec、endSec，须覆盖全部口播
                    - segments[] 为语义分段 fallback，每条含 text、startSec、endSec
                    - 参考文案仅用于校正同音字，不得改变时间戳
                    - 仅输出 JSON，无 markdown：
                    {"fullText":"...","words":[{"text":"大","startSec":0.0,"endSec":0.12}],"segments":[{"text":"...","startSec":0.0,"endSec":1.5}]}
                    """;

            String userText = "请听写以下口播视频的全部台词并标注时间戳。";
            if (StrUtil.isNotBlank(referenceScript)) {
                userText += "\n\n【参考口播文案（仅用于校正用字，时间戳以音频为准）】\n" + referenceScript.trim();
            }

            String content = chatCompletionWithVideo(system, userText, videoUrlForModel);
            return parseTranscriptResult(content);
        } catch (Exception e) {
            log.warn("[销售创作台·听写] 听写失败，合成将回退字数线性对齐: {}", e.getMessage());
            return empty;
        } finally {
            if (workDir != null) {
                deleteRecursively(workDir);
            }
        }
    }

    private SalesBrollTranscriptResult parseTranscriptResult(String content) throws Exception {
        SalesBrollTranscriptResult result = new SalesBrollTranscriptResult();
        if (StrUtil.isBlank(content)) {
            return result;
        }
        String jsonStr = content.trim();
        int fenceStart = jsonStr.indexOf("```json");
        if (fenceStart >= 0) {
            jsonStr = jsonStr.substring(fenceStart + 7);
            int fenceEnd = jsonStr.indexOf("```");
            if (fenceEnd > 0) {
                jsonStr = jsonStr.substring(0, fenceEnd);
            }
        }
        int start = jsonStr.indexOf('{');
        int end = jsonStr.lastIndexOf('}');
        if (start >= 0 && end > start) {
            jsonStr = jsonStr.substring(start, end + 1);
        }

        JsonNode root = objectMapper.readTree(jsonStr);
        result.setFullText(root.path("fullText").asText(""));

        JsonNode words = root.path("words");
        if (words.isArray()) {
            for (JsonNode w : words) {
                SalesBrollWordTimestamp word = new SalesBrollWordTimestamp();
                word.setText(w.path("text").asText(""));
                word.setStartSec(w.path("startSec").asDouble(0));
                word.setEndSec(w.path("endSec").asDouble(0));
                if (StrUtil.isNotBlank(word.getText()) && word.getEndSec() >= word.getStartSec()) {
                    result.getWords().add(word);
                }
            }
        }

        JsonNode segments = root.path("segments");
        if (segments.isArray()) {
            for (JsonNode s : segments) {
                SalesBrollSpeechSegment seg = new SalesBrollSpeechSegment();
                seg.setText(s.path("text").asText(""));
                seg.setStartSec(s.path("startSec").asDouble(0));
                seg.setEndSec(s.path("endSec").asDouble(0));
                if (StrUtil.isNotBlank(seg.getText()) && seg.getEndSec() >= seg.getStartSec()) {
                    result.getSegments().add(seg);
                }
            }
        }

        log.info("[销售创作台·听写] 完成 words={} segments={} fullTextLen={}",
                result.getWords().size(), result.getSegments().size(),
                result.getFullText() == null ? 0 : result.getFullText().length());
        return result;
    }

    @SuppressWarnings("unchecked")
    private String chatCompletionWithVideo(String systemPrompt, String userText, String videoUrl) {
        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        Map<String, Object> videoPart = new HashMap<>();
        videoPart.put("type", "video_url");
        videoPart.put("video_url", Map.of("url", videoUrl));

        Map<String, Object> textPart = new HashMap<>();
        textPart.put("type", "text");
        textPart.put("text", userText);

        List<Map<String, Object>> userContent = List.of(videoPart, textPart);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userContent)
        ));
        requestBody.put("temperature", 0.1);
        requestBody.put("max_tokens", 8000);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        ResponseEntity<Map> response = restTemplate.exchange(endpoint, HttpMethod.POST, entity, Map.class);
        if (response.getStatusCode() != HttpStatus.OK || response.getBody() == null) {
            throw new IllegalStateException("听写 LLM 响应异常: " + response.getStatusCode());
        }
        Map<String, Object> body = response.getBody();
        List<Map<String, Object>> choices = (List<Map<String, Object>>) body.get("choices");
        if (choices == null || choices.isEmpty()) {
            throw new IllegalStateException("听写 LLM 未返回 choices");
        }
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        return (String) message.get("content");
    }

    private static boolean isLikelyPublicUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        String lower = url.toLowerCase();
        return lower.startsWith("https://") && !lower.contains("localhost") && !lower.contains("127.0.0.1");
    }

    private void downloadToFile(String url, Path dest) throws Exception {
        if (ossService.tryDownloadToFile(url.trim(), dest)) {
            return;
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url.trim()))
                .timeout(Duration.ofSeconds(Math.max(60, ffmpegProperties.getDownloadReadTimeoutSec())))
                .GET()
                .build();
        HttpResponse<Path> response = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(10, ffmpegProperties.getDownloadConnectTimeoutSec())))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .proxy(ProxySelector.of(null))
                .build()
                .send(request, HttpResponse.BodyHandlers.ofFile(dest));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("下载口播视频失败 status=" + response.statusCode());
        }
    }

    private Path resolveWorkRoot() throws Exception {
        String configured = ffmpegProperties.getWorkDir();
        Path root = StrUtil.isNotBlank(configured)
                ? Path.of(configured.trim())
                : Path.of(System.getProperty("java.io.tmpdir"), "sales-broll-compose");
        return Files.createDirectories(root);
    }

    private static void deleteRecursively(Path path) {
        try {
            if (Files.isDirectory(path)) {
                try (var stream = Files.list(path)) {
                    stream.forEach(SalesBrollDoubaoSpeechTranscriptService::deleteRecursively);
                }
            }
            Files.deleteIfExists(path);
        } catch (Exception ignored) {
        }
    }

    /**
     * 用 FFmpeg 降低码率压缩视频，保证文件大小 <= 50 MiB 以通过火山多模态 API 限制。
     * 音频原样复制（-c:a copy），仅压缩视频轨道。
     */
    private void compressVideo(Path input, Path output) throws Exception {
        List<String> args = new java.util.ArrayList<>(List.of(
                "-y",
                "-i", input.toAbsolutePath().toString(),
                "-c:v", "libx264",
                "-b:v", "2M",
                "-maxrate", "2M",
                "-bufsize", "4M",
                "-preset", "fast",
                "-c:a", "copy",
                "-movflags", "+faststart",
                output.toAbsolutePath().toString()
        ));
        javeFfmpegExecutor.runFfmpegCommand(args, ffmpegProperties.getCommandTimeoutSec());
        if (!Files.isRegularFile(output) || Files.size(output) <= 0) {
            throw new IllegalStateException("视频压缩后输出文件为空");
        }
    }
}
