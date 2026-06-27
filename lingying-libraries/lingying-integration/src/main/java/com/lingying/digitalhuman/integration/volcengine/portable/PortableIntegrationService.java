package com.lingying.digitalhuman.integration.volcengine.portable;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.ai.dto.AiAsyncTaskStatus;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageRequest;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageResult;
import com.lingying.digitalhuman.integration.ai.dto.VideoGenerationTaskResult;
import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;
import com.lingying.digitalhuman.integration.volcengine.mapper.VolcImageToVideoTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 火山方舟 HTTP 能力入口：文生图 + 真人参考图生视频（配置见 integration.doubao）。
 * 业务层请使用 {@link com.lingying.digitalhuman.integration.ai.facade.AiIntegrationFacade}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "integration.doubao", name = "api-key")
public class PortableIntegrationService {

    private final DoubaoProperties doubaoProperties;
    private final PortableTextToImageService textToImageService;
    private final ObjectProvider<PortableRealPersonImageToVideoService> realPersonVideoServiceProvider;

    public TextToImageResult generateImage(TextToImageRequest request) {
        ensureConfigured();
        return textToImageService.generate(request);
    }

    public String submitRealPersonVideo(String userKey,
                                        String publicImageUrl,
                                        String prompt,
                                        String model,
                                        String ratio,
                                        String resolution,
                                        int durationSeconds,
                                        boolean generateAudio) {
        List<String> urls = new ArrayList<>();
        urls.add(publicImageUrl);
        return submitRealPersonVideo(userKey, urls, prompt, model, ratio, resolution, durationSeconds, generateAudio);
    }

    public String submitRealPersonVideo(String userKey,
                                        List<String> publicImageUrls,
                                        String prompt,
                                        String model,
                                        String ratio,
                                        String resolution,
                                        int durationSeconds,
                                        boolean generateAudio) {
        ensureConfigured();
        PortableRealPersonImageToVideoService realPersonVideoService = requireRealPersonVideoService();
        try {
            PortableRealPersonImageToVideoService.PortableVideoOptions options = buildVideoOptions(
                    model, ratio, resolution, durationSeconds, generateAudio);
            log.info("图生视频提交 userKey={}, model={}, imageCount={}",
                    userKey, model, publicImageUrls == null ? 0 : publicImageUrls.size());
            PortableRealPersonImageToVideoService.PortableSubmitResult submit =
                    realPersonVideoService.submitRealPersonReferenceVideo(
                            userKey, publicImageUrls, prompt, options);
            if (StrUtil.isBlank(submit.getTaskId())) {
                throw BusinessException.error("图生视频任务提交失败：未返回任务 ID");
            }
            log.info("图生视频任务已提交 taskId={}", submit.getTaskId());
            return submit.getTaskId();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("图生视频提交异常", e);
            throw BusinessException.error("图生视频提交失败: " + e.getMessage());
        }
    }

    public VideoGenerationTaskResult getImageToVideoTask(String taskId) {
        ensureConfigured();
        try {
            String statusJson = requireRealPersonVideoService().getTask(taskId);
            return VolcImageToVideoTaskMapper.fromStatusJson(taskId, statusJson);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("图生视频查询异常 taskId={}", taskId, e);
            throw BusinessException.error("图生视频查询失败: " + e.getMessage());
        }
    }

    public String pollImageToVideoUntilFinished(String taskId) {
        ensureConfigured();
        try {
            return waitVideoUntilFinished(taskId, requireRealPersonVideoService());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("图生视频轮询异常 taskId={}", taskId, e);
            throw BusinessException.error("图生视频失败: " + e.getMessage());
        }
    }

    public String generateRealPersonVideo(String userKey,
                                          String publicImageUrl,
                                          String prompt,
                                          String model,
                                          String ratio,
                                          String resolution,
                                          int durationSeconds,
                                          boolean generateAudio) {
        String taskId = submitRealPersonVideo(userKey, publicImageUrl, prompt, model, ratio, resolution,
                durationSeconds, generateAudio);
        return pollImageToVideoUntilFinished(taskId);
    }

    public String generateRealPersonVideo(String userKey,
                                          List<String> publicImageUrls,
                                          String prompt,
                                          String model,
                                          String ratio,
                                          String resolution,
                                          int durationSeconds,
                                          boolean generateAudio) {
        String taskId = submitRealPersonVideo(userKey, publicImageUrls, prompt, model, ratio, resolution,
                durationSeconds, generateAudio);
        return pollImageToVideoUntilFinished(taskId);
    }

    private static PortableRealPersonImageToVideoService.PortableVideoOptions buildVideoOptions(
            String model, String ratio, String resolution, int durationSeconds, boolean generateAudio) {
        PortableRealPersonImageToVideoService.PortableVideoOptions options =
                new PortableRealPersonImageToVideoService.PortableVideoOptions();
        options.setModel(model);
        options.setRatio(ratio);
        options.setResolution(resolution);
        options.setDurationSeconds(durationSeconds);
        options.setGenerateAudio(generateAudio);
        options.setReturnLastFrame(false);
        options.setWatermark(false);
        return options;
    }

    private String waitVideoUntilFinished(String taskId, PortableRealPersonImageToVideoService realPersonVideoService)
            throws Exception {
        DoubaoProperties.Portable portable = doubaoProperties.getPortable();
        long pollMaxWaitMs = portable != null ? portable.getPollMaxWaitMs() : 900_000L;
        long pollIntervalMs = portable != null ? portable.getPollIntervalMs() : 3_000L;

        long deadline = System.currentTimeMillis() + pollMaxWaitMs;
        long interval = Math.max(pollIntervalMs, 500L);
        long waitStartMs = System.currentTimeMillis();
        int pollRound = 0;
        log.info("图生视频轮询开始 taskId={}, pollMaxWaitMs={}, pollIntervalMs={}", taskId, pollMaxWaitMs, interval);
        while (System.currentTimeMillis() < deadline) {
            pollRound++;
            VideoGenerationTaskResult result = getImageToVideoTask(taskId);
            AiAsyncTaskStatus status = result.getTaskStatus();
            log.info("图生视频轮询 taskId={}, round={}, status={}, elapsedMs={}",
                    taskId, pollRound, status, System.currentTimeMillis() - waitStartMs);
            if (status == AiAsyncTaskStatus.SUCCEEDED) {
                if (StrUtil.isBlank(result.getVideoUrl())) {
                    throw BusinessException.error("图生视频成功但未返回视频地址");
                }
                return result.getVideoUrl();
            }
            if (status != null && status.isTerminal() && status != AiAsyncTaskStatus.SUCCEEDED) {
                throw BusinessException.error("图生视频失败: "
                        + StrUtil.blankToDefault(result.getErrorMessage(), status.name()));
            }
            Thread.sleep(interval);
        }
        throw BusinessException.error("等待图生视频任务超时, taskId=" + taskId);
    }

    private PortableRealPersonImageToVideoService requireRealPersonVideoService() {
        PortableRealPersonImageToVideoService service = realPersonVideoServiceProvider.getIfAvailable();
        if (service == null) {
            throw BusinessException.error(
                    "图生视频未配置私域素材，请设置 integration.doubao.portable.private-asset.access-key/secret-key");
        }
        return service;
    }

    private void ensureConfigured() {
        if (!doubaoProperties.isPortableEnabled()) {
            throw BusinessException.error("方舟 HTTP 能力未启用，请配置 integration.doubao.portable.enabled=true");
        }
        if (StrUtil.isBlank(doubaoProperties.getApiKey())) {
            throw BusinessException.error("火山方舟 API Key 未配置，请设置 integration.doubao.api-key");
        }
    }
}
