package com.lingying.digitalhuman.schedule.salescreative.service;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollFfmpegProperties;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeInsert;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeRequest;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeResult;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollTranscriptResult;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollJaveFfmpegExecutor;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollTimelineAligner;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 使用 JAVE2 内置 FFmpeg 将空镜视频按规划帧区间叠加到口播成片上。
 */
@Slf4j
@Service
public class SalesBrollVideoComposeService {

    @Resource
    private SalesBrollFfmpegProperties ffmpegProperties;

    @Resource
    private OssService ossService;

    @Resource
    private SalesBrollJaveFfmpegExecutor javeFfmpegExecutor;

    @Resource
    private SalesBrollDoubaoSpeechTranscriptService speechTranscriptService;

    public String composeToUrl(String mainVideoUrl, String scriptText, int timelineFps,
                               List<SalesBrollComposeInsert> inserts) {
        SalesBrollComposeRequest request = new SalesBrollComposeRequest();
        request.setMainVideoUrl(mainVideoUrl);
        request.setScriptText(scriptText);
        request.setTimelineFps(timelineFps);
        request.setInserts(inserts);
        return compose(request).getComposedVideoUrl();
    }
    public SalesBrollComposeResult compose(SalesBrollComposeRequest request) {
        if (!Boolean.TRUE.equals(ffmpegProperties.getEnabled())) {
            throw BusinessException.error("空镜 FFmpeg 合成未启用（sales.broll.ffmpeg.enabled=true）");
        }
        validateHttpUrl(request.getMainVideoUrl(), "口播视频 URL");

        int fps = request.getTimelineFps() == null || request.getTimelineFps() <= 0
                ? 30 : request.getTimelineFps();

        List<SalesBrollComposeInsert> inserts = request.getInserts().stream()
                .filter(i -> StrUtil.isNotBlank(i.getBrollVideoUrl()))
                .collect(Collectors.toList());
        if (inserts.isEmpty()) {
            throw BusinessException.error("无有效空镜插入片段");
        }
        for (SalesBrollComposeInsert insert : inserts) {
            validateHttpUrl(insert.getBrollVideoUrl(), "空镜视频 URL");
        }

        Path workDir = null;
        try {
            workDir = Files.createDirectories(resolveWorkRoot().resolve("job-" + UUID.randomUUID()));
            Path mainFile = workDir.resolve("main.mp4");
            downloadToFile(request.getMainVideoUrl(), mainFile);

            SalesBrollJaveFfmpegExecutor.VideoProbe mainProbe = javeFfmpegExecutor.probeVideo(
                    mainFile, ffmpegProperties.getDefaultWidth(), ffmpegProperties.getDefaultHeight());
            int width = mainProbe.width() > 0 ? mainProbe.width() : ffmpegProperties.getDefaultWidth();
            int height = mainProbe.height() > 0 ? mainProbe.height() : ffmpegProperties.getDefaultHeight();
            double mainDurationSec = mainProbe.durationSec() > 0 ? mainProbe.durationSec() : 0;

            if (StrUtil.isNotBlank(request.getScriptText()) && mainDurationSec > 0) {
                SalesBrollTranscriptResult transcript = speechTranscriptService.transcribeWithWords(
                        request.getMainVideoUrl(), request.getScriptText().trim());
                SalesBrollTimelineAligner.applyToInsertsWithTranscriptResult(
                        inserts, request.getScriptText().trim(), transcript, mainDurationSec, fps);
            } else if (StrUtil.isNotBlank(request.getScriptText())) {
                log.warn("[销售创作台·合成] 未能探测口播时长，空镜仍使用规划帧区间");
            }
            inserts = sortAndValidateInsertFrames(inserts);
            if (inserts.isEmpty()) {
                throw BusinessException.error("空镜对齐后无有效插入片段（可能因相邻 anchor 过近被跳过）");
            }

            List<Path> brollFiles = new ArrayList<>();
            List<OverlaySpec> overlaySpecs = new ArrayList<>();
            int idx = 0;
            for (SalesBrollComposeInsert insert : inserts) {
                Path brollFile = workDir.resolve("broll-" + (++idx) + ".mp4");
                downloadToFile(insert.getBrollVideoUrl(), brollFile);
                brollFiles.add(brollFile);
                double startSec = insert.getInsertStartFrame() / (double) fps;
                double endSec = (insert.getInsertEndFrame() + 1) / (double) fps;
                double duration = Math.max(0.05, endSec - startSec);
                overlaySpecs.add(new OverlaySpec(startSec, endSec, duration));
                log.info("[销售创作台·合成] shotId={} frames=[{}-{}] sec=[{}-{}] duration={}",
                        insert.getShotId(), insert.getInsertStartFrame(), insert.getInsertEndFrame(),
                        startSec, endSec, duration);
            }

            Path outputFile = workDir.resolve("composed.mp4");
            runFfmpegOverlay(mainFile, brollFiles, overlaySpecs, width, height, outputFile);

            String composedUrl = ossService.uploadLocalFile(outputFile, ffmpegProperties.getOssKeyPrefix());

            SalesBrollComposeResult result = new SalesBrollComposeResult();
            result.setOriginalVideoUrl(request.getMainVideoUrl());
            result.setComposedVideoUrl(composedUrl);
            result.setAppliedInsertCount(inserts.size());
            result.setMessage("已完成口播视频与 " + inserts.size() + " 条空镜的合成");
            log.info("[销售创作台·合成] 完成 composedUrl={}", composedUrl);

            return result;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("[销售创作台·合成] 失败", e);
            throw BusinessException.error("空镜合成失败: " + e.getMessage());
        } finally {
            if (workDir != null) {
                deleteRecursively(workDir);
            }
        }
    }

    private void runFfmpegOverlay(Path mainFile, List<Path> brollFiles, List<OverlaySpec> specs,
                                  int width, int height, Path outputFile) throws Exception {
        String filter = buildOverlayFilter(specs, width, height);
        List<String> args = new ArrayList<>();
        args.add("-y");
        args.add("-i");
        args.add(mainFile.toAbsolutePath().toString());
        for (Path broll : brollFiles) {
            args.add("-i");
            args.add(broll.toAbsolutePath().toString());
        }
        args.add("-filter_complex");
        args.add(filter);
        args.add("-map");
        args.add("[vout]");
        args.add("-map");
        args.add("0:a?");
        args.add("-c:v");
        args.add("libx264");
        args.add("-preset");
        args.add("fast");
        args.add("-crf");
        args.add("23");
        args.add("-c:a");
        args.add("copy");
        args.add("-movflags");
        args.add("+faststart");
        args.add(outputFile.toAbsolutePath().toString());

        javeFfmpegExecutor.runFfmpegCommand(args, ffmpegProperties.getCommandTimeoutSec());
        if (!Files.isRegularFile(outputFile) || Files.size(outputFile) <= 0) {
            throw new IllegalStateException("合成输出文件为空");
        }
    }

    private String buildOverlayFilter(List<OverlaySpec> specs, int width, int height) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < specs.size(); i++) {
            int inputIdx = i + 1;
            OverlaySpec spec = specs.get(i);
            String label = "b" + i;
            // 空镜 PTS 须与主时间轴对齐：仅 reset 到 0 时 overlay 会按主片 t 取帧，插入点处会一直卡在空镜首帧
            sb.append(String.format(Locale.ROOT,
                    "[%d:v]trim=duration=%.3f,setpts=PTS-STARTPTS+%.3f/TB,"
                            + "scale=%d:%d:force_original_aspect_ratio=decrease,"
                            + "pad=%d:%d:(ow-iw)/2:(oh-ih)/2,setsar=1,fps=30[%s];",
                    inputIdx, spec.durationSec, spec.startSec, width, height, width, height, label));
        }
        String prev = "0:v";
        for (int i = 0; i < specs.size(); i++) {
            OverlaySpec spec = specs.get(i);
            String outLabel = i == specs.size() - 1 ? "vout" : "v" + i;
            String enable = String.format(Locale.ROOT, "enable='between(t,%.3f,%.3f)'",
                    spec.startSec, spec.endSec);
            sb.append(String.format(Locale.ROOT, "[%s][b%d]overlay=0:0:%s[%s];",
                    prev, i, enable, outLabel));
            prev = outLabel;
        }
        if (sb.charAt(sb.length() - 1) == ';') {
            sb.setLength(sb.length() - 1);
        }
        return sb.toString();
    }

    private void downloadToFile(String url, Path dest) throws Exception {
        String trimmed = url.trim();
        log.info("[销售创作台·合成] 开始下载 {}", abbreviateUrl(trimmed));
        if (dest.getParent() != null) {
            Files.createDirectories(dest.getParent());
        }
        if (ossService.tryDownloadToFile(trimmed, dest)) {
            ensureDownloadedNonEmpty(trimmed, dest);
            log.info("[销售创作台·合成] OSS SDK 下载完成 -> {}", dest.getFileName());
            return;
        }

        int maxRetries = Math.max(1, ffmpegProperties.getDownloadMaxRetries());
        Duration readTimeout = Duration.ofSeconds(
                Math.max(60, ffmpegProperties.getDownloadReadTimeoutSec()));
        Exception last = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                httpDownloadToFile(trimmed, dest, readTimeout);
                ensureDownloadedNonEmpty(trimmed, dest);
                log.info("[销售创作台·合成] HTTP 下载完成 attempt={} -> {}", attempt, dest.getFileName());
                return;
            } catch (Exception e) {
                last = e;
                log.warn("[销售创作台·合成] HTTP 下载失败 attempt={}/{} url={}",
                        attempt, maxRetries, abbreviateUrl(trimmed), e);
                Files.deleteIfExists(dest);
                if (attempt < maxRetries) {
                    Thread.sleep(1500L * attempt);
                }
            }
        }
        throw last != null ? last : new IllegalStateException("下载失败: " + trimmed);
    }

    private void httpDownloadToFile(String url, Path dest, Duration readTimeout) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(readTimeout)
                .GET()
                .build();
        HttpResponse<Path> response = composeHttpClient().send(
                request,
                HttpResponse.BodyHandlers.ofFile(
                        dest,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE));
        int code = response.statusCode();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP 下载失败 status=" + code + " url=" + url);
        }
    }

    private static void ensureDownloadedNonEmpty(String url, Path dest) throws Exception {
        if (!Files.isRegularFile(dest) || Files.size(dest) <= 0) {
            throw new IllegalStateException("下载视频为空: " + url);
        }
    }

    private static String abbreviateUrl(String url) {
        if (url == null) {
            return "";
        }
        return url.length() <= 120 ? url : url.substring(0, 120) + "...";
    }

    /** 不走系统代理，避免 Socks 代理导致外网 CDN（如 t8star）连接超时 */
    private HttpClient composeHttpClient() {
        int connectSec = Math.max(10, ffmpegProperties.getDownloadConnectTimeoutSec());
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(connectSec))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .proxy(ProxySelector.of(null))
                .build();
    }

    private Path resolveWorkRoot() throws Exception {
        String configured = ffmpegProperties.getWorkDir();
        Path root = StrUtil.isNotBlank(configured)
                ? Path.of(configured.trim())
                : Path.of(System.getProperty("java.io.tmpdir"), "sales-broll-compose");
        return Files.createDirectories(root);
    }

    private static void validateHttpUrl(String url, String label) {
        if (StrUtil.isBlank(url)) {
            throw BusinessException.error(label + " 不能为空");
        }
        String lower = url.trim().toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw BusinessException.error(label + " 必须为 http(s) 地址");
        }
    }

    /** 时间轴对齐后再排序，避免 insertStartFrame 为 null 时 comparingInt NPE。 */
    static List<SalesBrollComposeInsert> sortAndValidateInsertFrames(List<SalesBrollComposeInsert> inserts) {
        for (SalesBrollComposeInsert insert : inserts) {
            if (insert.getInsertStartFrame() == null || insert.getInsertEndFrame() == null) {
                throw BusinessException.error("空镜帧区间缺失: " + insert.getShotId());
            }
            if (insert.getInsertEndFrame() < insert.getInsertStartFrame()) {
                throw BusinessException.error("空镜帧区间非法: " + insert.getShotId());
            }
        }
        return inserts.stream()
                .sorted(Comparator.comparing(SalesBrollComposeInsert::getInsertStartFrame))
                .collect(Collectors.toList());
    }

    private static Long parseVideoProjectId(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw BusinessException.error("视频作品 ID 无效: " + raw);
        }
    }

    private static void deleteRecursively(Path path) {
        try {
            if (Files.isDirectory(path)) {
                try (var stream = Files.list(path)) {
                    stream.forEach(SalesBrollVideoComposeService::deleteRecursively);
                }
            }
            Files.deleteIfExists(path);
        } catch (Exception e) {
            log.warn("清理临时目录失败: {}", path, e);
        }
    }

    private record OverlaySpec(double startSec, double endSec, double durationSec) {
    }
}
