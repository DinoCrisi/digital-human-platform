package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ws.schild.jave.MultimediaObject;
import ws.schild.jave.info.MultimediaInfo;
import ws.schild.jave.info.VideoInfo;
import ws.schild.jave.info.VideoSize;
import ws.schild.jave.process.ProcessWrapper;
import ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 基于 JAVE2（jave-all-deps 内置 FFmpeg）执行探测与 filter_complex 合成，无需本机安装 ffmpeg/ffprobe。
 */
@Slf4j
@Component
public class SalesBrollJaveFfmpegExecutor {

    private final DefaultFFMPEGLocator ffmpegLocator = new DefaultFFMPEGLocator();

    public record VideoProbe(int width, int height, double durationSec) {
    }

    /** 使用 JAVE 内置 ffprobe 逻辑探测本地视频宽高与时长（毫秒精度） */
    public VideoProbe probeVideo(Path videoFile, int defaultWidth, int defaultHeight) {
        int width = defaultWidth;
        int height = defaultHeight;
        double durationSec = 0;
        try {
            MultimediaObject media = new MultimediaObject(videoFile.toFile());
            MultimediaInfo info = media.getInfo();
            VideoInfo video = info.getVideo();
            if (video != null) {
                VideoSize size = video.getSize();
                if (size != null) {
                    Integer w = size.getWidth();
                    Integer h = size.getHeight();
                    if (w != null && h != null && w > 0 && h > 0) {
                        width = w;
                        height = h;
                    }
                }
            }
            long durationMs = info.getDuration();
            if (durationMs > 0) {
                durationSec = durationMs / 1000.0;
            }
            log.info("[销售创作台·合成] JAVE 探测 {} -> {}x{} duration={}s",
                    videoFile.getFileName(), width, height, durationSec);
        } catch (Exception e) {
            log.warn("[销售创作台·合成] JAVE 探测失败，使用默认 {}x{}: {}",
                    defaultWidth, defaultHeight, videoFile.getFileName(), e);
        }
        return new VideoProbe(width, height, durationSec);
    }

    /** 使用 JAVE 解压的内置 FFmpeg 执行命令（arguments 不含 ffmpeg 可执行文件名本身） */
    public void runFfmpegCommand(List<String> arguments, int timeoutSec) throws Exception {
        String ffmpegPath = ffmpegLocator.getExecutablePath();
        log.info("[销售创作台·合成] JAVE FFmpeg: {} {}", ffmpegPath, String.join(" ", arguments));

        ProcessWrapper process = new ProcessWrapper(ffmpegPath);
        for (String arg : arguments) {
            process.addArgument(arg);
        }

        ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "sales-broll-jave-ffmpeg");
            t.setDaemon(true);
            return t;
        });
        try {
            Future<String> future = executor.submit(() -> {
                try {
                    process.execute();
                    return readStream(process.getErrorStream()) + readStream(process.getInputStream());
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
            String output;
            try {
                output = future.get(timeoutSec, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                process.destroy();
                throw new IllegalStateException("JAVE FFmpeg 执行超时（" + timeoutSec + "s）");
            }
            int exit = process.getProcessExitCode();
            if (exit != 0) {
                log.error("[销售创作台·合成] JAVE FFmpeg 失败 exit={} output=\n{}", exit, output);
                throw new IllegalStateException("JAVE FFmpeg 执行失败 exit=" + exit);
            }
        } finally {
            executor.shutdownNow();
            process.close();
        }
    }

    private static String readStream(java.io.InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }
}
