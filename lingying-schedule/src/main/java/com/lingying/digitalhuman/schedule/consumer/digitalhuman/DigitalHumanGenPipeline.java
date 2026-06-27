package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.integration.ai.facade.AiIntegrationFacade;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.utils.MediaUrlClassifier;
import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;
import com.lingying.digitalhuman.integration.ai.dto.AiAsyncTaskStatus;
import com.lingying.digitalhuman.schedule.service.IAiModelService;
import com.lingying.digitalhuman.schedule.service.IAssetDhImgService;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * 文生/图生数字人：火山图生视频 + Duix 训练编排。
 */
@Slf4j
@Component
public class DigitalHumanGenPipeline {

    @Resource
    private IAssetDigitalHumanService digitalHumanService;
    @Resource
    private IAssetDhImgService assetDhImgService;
    @Resource
    private IAiModelService aiModelService;
    @Resource
    private AiIntegrationFacade aiIntegrationFacade;
    @Resource
    private DoubaoProperties doubaoProperties;
    @Resource
    private OssService ossService;
    @Resource
    private DigitalHumanGenTaskSupport genTaskSupport;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    @Qualifier("dhPollExecutor")
    private Executor dhPollExecutor;

    /**
     * 根据数字人当前中间态决定续跑阶段（Consumer 与补偿 Job 共用）。
     */
    public enum ResumeStage {
        DUIX_TRAIN_ONLY,
        VOLC_POLL_THEN_TRAIN,
        VOLC_FROM_SCRATCH
    }

    public ResumeStage resolveResumeStage(AssetDigitalHuman dh) {
        return resolveResumeStage(dh, ossService::isOwnBucketUrl);
    }

    static ResumeStage resolveResumeStage(AssetDigitalHuman dh, Predicate<String> isOwnOssUrl) {
        if (dh == null) {
            throw BusinessException.error("数字人不存在");
        }
        if (StrUtil.isNotBlank(dh.getTrainingVideoUrl()) && StrUtil.isBlank(dh.getThirdpartyId())) {
            if (isOwnOssUrl.test(dh.getTrainingVideoUrl())) {
                return ResumeStage.DUIX_TRAIN_ONLY;
            }
            log.warn(">>>> 数字人 {} trainingVideoUrl 非自有 OSS，将重新图生视频", dh.getId());
            return ResumeStage.VOLC_FROM_SCRATCH;
        }
        if (StrUtil.isNotBlank(dh.getThirdpartyVideoTaskCode()) && StrUtil.isBlank(dh.getTrainingVideoUrl())) {
            return ResumeStage.VOLC_POLL_THEN_TRAIN;
        }
        return ResumeStage.VOLC_FROM_SCRATCH;
    }

    /**
     * 从当前中间态续跑（与 Text/Img Consumer 分支一致）。
     */
    public void resumeFromCurrentState(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        if (isGenerationComplete(dh)) {
            log.info(">>>> 数字人 {} 已生成完成，跳过重复编排", dh.getId());
            if (StrUtil.isNotBlank(taskId) || StrUtil.isNotBlank(sseId)) {
                genTaskSupport.broadcastResult(taskId, sseId, dh.getId(), 1, "数字人生成成功", dh.getTrainingVideoUrl());
            }
            return;
        }
        ResumeStage stage = resolveResumeStage(dh);
        if (stage == ResumeStage.VOLC_FROM_SCRATCH && StrUtil.isNotBlank(dh.getThirdpartyVideoTaskCode())) {
            clearVolcIntermediateState(dh.getId());
            dh.setThirdpartyVideoTaskCode(null);
            dh.setTrainingVideoUrl(null);
        }
        switch (stage) {
            case DUIX_TRAIN_ONLY -> resumeDuixTrainOnly(dh, userId, taskId, sseId);
            case VOLC_POLL_THEN_TRAIN -> resumeVolcPollThenTrain(dh, userId, taskId, sseId);
            case VOLC_FROM_SCRATCH -> runVolcVideoThenDuixTrain(dh, userId, taskId, sseId);
        }
    }

    /**
     * 完整流程：提交火山 → 落库 taskCode → 轮询 → OSS → Duix 训练。
     */
    public void runVolcVideoThenDuixTrain(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        Long dhId = dh.getId();
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dhId);
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            // Watchdog 模式（leaseTime=-1）：如果外部（如 runMainBranch）已持锁则重入；
            // 否则在此获取，防止补偿在 60 分钟轮询期间误介入
            acquired = lock.tryLock(10, -1, TimeUnit.SECONDS);
            if (!acquired) {
                log.warn(">>>> 数字人 {} 图生视频同步分支获取锁超时，跳过", dhId);
                return;
            }
            runVolcVideoThenDuixTrainInternal(dh, userId, taskId, sseId, true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn(">>>> 数字人 {} 图生视频同步分支被中断", dhId);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void runVolcVideoThenDuixTrainWithoutRegenerate(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        runVolcVideoThenDuixTrainInternal(dh, userId, taskId, sseId, false);
    }

    private void runVolcVideoThenDuixTrainInternal(AssetDigitalHuman dh, Long userId, String taskId, String sseId,
                                                    boolean allowUploadRegenerate)
            throws IOException {
        DigitalHumanVideoModelContext modelCtx = resolveVideoModel(dh);
        List<String> imageUrls = assetDhImgService.listReferenceImageUrls(dh.getId(), dh.getCoverUrl());
        if (CollUtil.isEmpty(imageUrls)) {
            throw BusinessException.error("人像图片地址为空，无法图生视频");
        }

        String prompt = buildVideoPrompt(dh, imageUrls.get(0));
        log.info(">>>> 数字人 {} 图生视频 promptLen={}, generateAudio={}, spokenFrom={}",
                dh.getId(), prompt.length(), doubaoProperties.isTextDhVideoGenerateAudio(),
                StrUtil.isBlank(dh.getVideoSpokenScript()) ? "default" : "user");
        log.debug(">>>> 数字人 {} 图生视频 prompt={}", dh.getId(), DoubaoProperties.abbreviatePromptForLog(prompt, 500));
        String userKey = String.valueOf(userId);
        int durationSeconds = resolveDurationSeconds();
        String resolution = resolveVideoResolution();

        String taskCode = imageUrls.size() == 1
                ? aiIntegrationFacade.submitRealPersonVideo(
                modelCtx.getAiProviderCode(), userKey, imageUrls.get(0), prompt,
                modelCtx.getModelCode(), "9:16", resolution, durationSeconds,
                doubaoProperties.isTextDhVideoGenerateAudio())
                : aiIntegrationFacade.submitRealPersonVideo(
                modelCtx.getAiProviderCode(), userKey, imageUrls, prompt,
                modelCtx.getModelCode(), "9:16", resolution, durationSeconds,
                doubaoProperties.isTextDhVideoGenerateAudio());

        persistVolcTaskCode(dh.getId(), taskCode);
        dh.setThirdpartyVideoTaskCode(taskCode);
        String doubaoVideoUrl = aiIntegrationFacade.pollImageToVideoUntilFinished(modelCtx.getAiProviderCode(), taskCode);
        finishWithTrainingVideo(dh, userId, taskId, sseId, doubaoVideoUrl, allowUploadRegenerate);
    }

    /**
     * 补偿：已有 thirdparty_video_task_code，仅续轮询火山。
     */
    public void resumeVolcPollThenTrain(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        Long dhId = dh.getId();
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dhId);
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(10, -1, TimeUnit.SECONDS);
            if (!acquired) {
                log.warn(">>>> 数字人 {} 续轮询同步分支获取锁超时，跳过", dhId);
                return;
            }
            resumeVolcPollThenTrainInternal(dh, userId, taskId, sseId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn(">>>> 数字人 {} 续轮询同步分支被中断", dhId);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void resumeVolcPollThenTrainInternal(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        if (StrUtil.isBlank(dh.getThirdpartyVideoTaskCode())) {
            throw BusinessException.error("火山任务 ID 为空，无法续轮询");
        }
        DigitalHumanVideoModelContext modelCtx = resolveVideoModel(dh);
        String aiProviderCode = modelCtx.getAiProviderCode();
        var taskResult = aiIntegrationFacade.getImageToVideoTask(aiProviderCode, dh.getThirdpartyVideoTaskCode());
        if (taskResult.getTaskStatus() != null && taskResult.getTaskStatus().isTerminal()
                && taskResult.getTaskStatus() != AiAsyncTaskStatus.SUCCEEDED) {
            log.warn(">>>> 数字人 {} 火山任务已失败/过期 status={}，将重新图生视频",
                    dh.getId(), taskResult.getTaskStatus());
            clearVolcIntermediateState(dh.getId());
            dh.setThirdpartyVideoTaskCode(null);
            runVolcVideoThenDuixTrain(dh, userId, taskId, sseId);
            return;
        }
        String doubaoVideoUrl;
        if (taskResult.getTaskStatus() == AiAsyncTaskStatus.SUCCEEDED
                && StrUtil.isNotBlank(taskResult.getVideoUrl())) {
            doubaoVideoUrl = taskResult.getVideoUrl();
        } else {
            doubaoVideoUrl = aiIntegrationFacade.pollImageToVideoUntilFinished(
                    aiProviderCode, dh.getThirdpartyVideoTaskCode());
        }
        finishWithTrainingVideo(dh, userId, taskId, sseId, doubaoVideoUrl, true);
    }

    /**
     * 补偿：无火山任务，从参考图重新提交。
     */
    public void resumeVolcFromScratch(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        runVolcVideoThenDuixTrain(dh, userId, taskId, sseId);
    }

    /**
     * 补偿：已有训练视频，仅 Duix 训练。
     */
    public void resumeDuixTrainOnly(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        if (StrUtil.isBlank(dh.getTrainingVideoUrl())) {
            throw BusinessException.error("训练视频地址为空");
        }
        if (!ossService.isOwnBucketUrl(dh.getTrainingVideoUrl())) {
            throw BusinessException.error("训练视频地址无效，请重试以重新生成");
        }
        String dhProviderCode = StrUtil.isNotBlank(dh.getDhProviderCode())
                ? dh.getDhProviderCode()
                : com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum.defaultProvider().getCode();
        genTaskSupport.trainDuixModel(dhProviderCode, dh.getId(), dh.getName(), dh.getTrainingVideoUrl());
        if (StrUtil.isNotBlank(taskId) || StrUtil.isNotBlank(sseId)) {
            genTaskSupport.broadcastResult(taskId, sseId, dh.getId(), 1, "数字人生成成功", dh.getTrainingVideoUrl());
        }
    }

    /**
     * 仅提交火山图生视频（同步、毫秒级），不轮询。落库 taskCode 后立即返回。
     * @return 火山 taskCode
     */
    public String submitVolcVideoOnly(AssetDigitalHuman dh, Long userId) throws IOException {
        DigitalHumanVideoModelContext modelCtx = resolveVideoModel(dh);
        List<String> imageUrls = assetDhImgService.listReferenceImageUrls(dh.getId(), dh.getCoverUrl());
        if (CollUtil.isEmpty(imageUrls)) {
            throw BusinessException.error("人像图片地址为空，无法图生视频");
        }

        String prompt = buildVideoPrompt(dh, imageUrls.get(0));
        log.info(">>>> 数字人 {} 提交火山图生视频, promptLen={}, generateAudio={}",
                dh.getId(), prompt.length(), doubaoProperties.isTextDhVideoGenerateAudio());
        log.debug(">>>> 数字人 {} 火山 prompt={}", dh.getId(), DoubaoProperties.abbreviatePromptForLog(prompt, 500));
        String userKey = String.valueOf(userId);
        int durationSeconds = resolveDurationSeconds();
        String resolution = resolveVideoResolution();

        String taskCode = imageUrls.size() == 1
                ? aiIntegrationFacade.submitRealPersonVideo(
                modelCtx.getAiProviderCode(), userKey, imageUrls.get(0), prompt,
                modelCtx.getModelCode(), "9:16", resolution, durationSeconds,
                doubaoProperties.isTextDhVideoGenerateAudio())
                : aiIntegrationFacade.submitRealPersonVideo(
                modelCtx.getAiProviderCode(), userKey, imageUrls, prompt,
                modelCtx.getModelCode(), "9:16", resolution, durationSeconds,
                doubaoProperties.isTextDhVideoGenerateAudio());

        persistVolcTaskCode(dh.getId(), taskCode);
        dh.setThirdpartyVideoTaskCode(taskCode);
        log.info(">>>> 数字人 {} 火山提交完成, taskCode={}", dh.getId(), taskCode);
        return taskCode;
    }

    /**
     * 仅异步轮询已有火山任务 + OSS + Duix 训练（已有 thirdpartyVideoTaskCode 时使用）。
     * @see #submitVolcAndFireAsync
     */
    public void fireAsyncPollOnly(AssetDigitalHuman dh, Long userId, String taskId, String sseId) {
        String taskCode = dh.getThirdpartyVideoTaskCode();
        if (StrUtil.isBlank(taskCode)) {
            throw BusinessException.error("火山任务 ID 为空，无法异步轮询");
        }

        Long dhId = dh.getId();
        CompletableFuture.runAsync(() -> {
            String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dhId);
            RLock lock = redissonClient.getLock(lockKey);
            boolean acquired = false;
            try {
                // 等最多 10s，等 mq-consumer 释放锁；然后 Watchdog 持锁，防止补偿介入
                acquired = lock.tryLock(10, -1, TimeUnit.SECONDS);
                if (!acquired) {
                    log.warn(">>>> 数字人 {} 异步续轮询获取锁超时（消费者异常？），跳过", dhId);
                    return;
                }
                log.info(">>>> 数字人 {} 异步续轮询开始, taskCode={}", dhId, taskCode);
                DigitalHumanVideoModelContext modelCtx = resolveVideoModel(dh);
                String aiProviderCode = modelCtx.getAiProviderCode();
                var taskResult = aiIntegrationFacade.getImageToVideoTask(aiProviderCode, taskCode);

                // 检查旧火山任务是否已过期/失败，若是则重新提交
                if (taskResult.getTaskStatus() != null && taskResult.getTaskStatus().isTerminal()
                        && taskResult.getTaskStatus() != AiAsyncTaskStatus.SUCCEEDED) {
                    log.warn(">>>> 数字人 {} 旧火山任务已失败/过期 status={}，重新提交", dhId, taskResult.getTaskStatus());
                    clearVolcIntermediateState(dhId);
                    String newTaskCode = submitVolcVideoOnly(dh, userId);
                    String doubaoVideoUrl = aiIntegrationFacade.pollImageToVideoUntilFinished(
                            modelCtx.getAiProviderCode(), newTaskCode);
                    finishWithTrainingVideo(dh, userId, taskId, sseId, doubaoVideoUrl, true);
                    return;
                }

                String doubaoVideoUrl;
                if (taskResult.getTaskStatus() == AiAsyncTaskStatus.SUCCEEDED
                        && StrUtil.isNotBlank(taskResult.getVideoUrl())) {
                    doubaoVideoUrl = taskResult.getVideoUrl();
                } else {
                    doubaoVideoUrl = aiIntegrationFacade.pollImageToVideoUntilFinished(aiProviderCode, taskCode);
                }
                finishWithTrainingVideo(dh, userId, taskId, sseId, doubaoVideoUrl, true);
            } catch (Exception e) {
                log.error(">>>> 数字人 {} 异步续轮询异常（补偿将接管）, taskCode={}", dhId, taskCode, e);
            } finally {
                if (acquired && lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
        }, dhPollExecutor);
    }

    /**
     * 提交火山（同步）+ 异步轮询 + OSS + Duix 训练（dhPollExecutor 线程）。
     * 异步部分持有 Redis 锁（Watchdog 模式），JVM 崩溃后约 30s 锁释放供补偿接管。
     */
    public void submitVolcAndFireAsync(AssetDigitalHuman dh, Long userId, String taskId, String sseId)
            throws IOException {
        String taskCode = submitVolcVideoOnly(dh, userId);
        dh.setThirdpartyVideoTaskCode(taskCode);
        Long dhId = dh.getId();

        CompletableFuture.runAsync(() -> {
            String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dhId);
            RLock lock = redissonClient.getLock(lockKey);
            boolean acquired = false;
            try {
                // 等最多 10s，等 mq-consumer 释放锁；然后 Watchdog 持锁，防止补偿介入
                acquired = lock.tryLock(10, -1, TimeUnit.SECONDS);
                if (!acquired) {
                    log.warn(">>>> 数字人 {} 异步轮询获取锁超时（消费者异常？），跳过", dhId);
                    return;
                }
                log.info(">>>> 数字人 {} 异步轮询开始, taskCode={}", dhId, taskCode);
                DigitalHumanVideoModelContext modelCtx = resolveVideoModel(dh);
                String doubaoVideoUrl = aiIntegrationFacade.pollImageToVideoUntilFinished(
                        modelCtx.getAiProviderCode(), taskCode);
                finishWithTrainingVideo(dh, userId, taskId, sseId, doubaoVideoUrl, true);
            } catch (Exception e) {
                log.error(">>>> 数字人 {} 异步轮询异常（补偿将接管）, taskCode={}", dhId, taskCode, e);
            } finally {
                if (acquired && lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
        }, dhPollExecutor);
    }

    public DigitalHumanVideoModelContext resolveVideoModel(AssetDigitalHuman dh) {
        Long modelId = dh.getVideoModelId();
        if (modelId == null) {
            throw BusinessException.error("视频模型未配置");
        }
        return DigitalHumanVideoModelContext.builder()
                .videoModelId(modelId)
                .modelCode(aiModelService.requireModelCode(modelId, AiModelTypeEnum.VIDEO))
                .aiProviderCode(aiModelService.requireProviderCode(modelId, AiModelTypeEnum.VIDEO))
                .build();
    }

    private void finishWithTrainingVideo(AssetDigitalHuman dh, Long userId, String taskId, String sseId,
                                         String doubaoVideoUrl, boolean allowVolcRegenerate) throws IOException {
        String trainingVideoUrl;
        try {
            trainingVideoUrl = ossService.uploadFromUrl(
                    doubaoVideoUrl, "lingying/digital-human/training-video", dh.getId());
        } catch (RuntimeException ex) {
            if (allowVolcRegenerate && shouldRegenerateAfterSourceTransferFailure(doubaoVideoUrl, ex)) {
                log.warn(">>>> 数字人 {} 火山视频转存 OSS 失败，将重新图生视频: {}",
                        dh.getId(), ex.getMessage());
                clearVolcIntermediateState(dh.getId());
                dh.setThirdpartyVideoTaskCode(null);
                dh.setTrainingVideoUrl(null);
                runVolcVideoThenDuixTrainWithoutRegenerate(dh, userId, taskId, sseId);
                return;
            }
            throw ex;
        }
        String resolvedTrainingVideoUrl = persistTrainingVideoUrl(dh.getId(), trainingVideoUrl);
        log.info(">>>> 数字人 {} 图生视频完成, ossUrl={}", dh.getId(), resolvedTrainingVideoUrl);

        AssetDigitalHuman fresh = digitalHumanService.getById(dh.getId());
        if (isGenerationComplete(fresh)) {
            log.info(">>>> 数字人 {} 已由并发流程完成 Duix 训练，跳过重复训练", dh.getId());
            genTaskSupport.broadcastResult(taskId, sseId, dh.getId(), 1, "数字人生成成功", fresh.getTrainingVideoUrl());
            return;
        }

        String dhProviderCode = StrUtil.isNotBlank(dh.getDhProviderCode())
                ? dh.getDhProviderCode()
                : com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum.defaultProvider().getCode();
        genTaskSupport.trainDuixModel(dhProviderCode, dh.getId(), dh.getName(), resolvedTrainingVideoUrl);
        genTaskSupport.broadcastResult(taskId, sseId, dh.getId(), 1, "数字人生成成功", resolvedTrainingVideoUrl);
    }

    /**
     * 数字人是否已完整生成（含第三方 modelId）。
     */
    public static boolean isGenerationComplete(AssetDigitalHuman dh) {
        return dh != null
                && ObjUtil.equals(dh.getStatus(), 1)
                && StrUtil.isNotBlank(dh.getThirdpartyId());
    }

    /**
     * 乐观写入 trainingVideoUrl；并发时复用已成功落库的值，避免误报失败。
     */
    private String persistTrainingVideoUrl(Long digitalHumanId, String trainingVideoUrl) {
        boolean updated = digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .eq(AssetDigitalHuman::getStatus, 0)
                .set(AssetDigitalHuman::getTrainingVideoUrl, trainingVideoUrl));
        if (updated) {
            return trainingVideoUrl;
        }
        AssetDigitalHuman fresh = digitalHumanService.getById(digitalHumanId);
        if (fresh == null) {
            throw BusinessException.error("数字人不存在");
        }
        if (isGenerationComplete(fresh)) {
            return StrUtil.blankToDefault(fresh.getTrainingVideoUrl(), trainingVideoUrl);
        }
        if (ObjUtil.equals(fresh.getStatus(), 0)
                && StrUtil.isNotBlank(fresh.getTrainingVideoUrl())
                && ossService.isOwnBucketUrl(fresh.getTrainingVideoUrl())) {
            log.info(">>>> 数字人 {} 训练视频地址已由并发流程写入，复用 existingUrl", digitalHumanId);
            return fresh.getTrainingVideoUrl();
        }
        if (ObjUtil.equals(fresh.getStatus(), 2)) {
            throw BusinessException.error("数字人已标记失败，无法更新训练视频地址");
        }
        log.warn(">>>> 数字人 {} 写入 trainingVideoUrl 未命中 status=0, currentStatus={}, existingUrl={}",
                digitalHumanId, fresh.getStatus(), fresh.getTrainingVideoUrl());
        throw BusinessException.error("更新训练视频地址失败");
    }

    private boolean shouldRegenerateAfterSourceTransferFailure(String sourceUrl, RuntimeException ex) {
        if (MediaUrlClassifier.isVolcTemporaryUrl(sourceUrl)) {
            return true;
        }
        String message = StrUtil.blankToDefault(ex.getMessage(), "").toLowerCase();
        return message.contains("403")
                || message.contains("401")
                || message.contains("404")
                || message.contains("上传视频到 oss 失败");
    }

    private void clearVolcIntermediateState(Long digitalHumanId) {
        digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .set(AssetDigitalHuman::getThirdpartyVideoTaskCode, null)
                .set(AssetDigitalHuman::getTrainingVideoUrl, null));
    }

    private void persistVolcTaskCode(Long digitalHumanId, String taskCode) {
        boolean updated = digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .eq(AssetDigitalHuman::getStatus, 0)
                .set(AssetDigitalHuman::getThirdpartyVideoTaskCode, taskCode)
                .set(AssetDigitalHuman::getUpdatedAt, java.time.LocalDateTime.now()));
        if (!updated) {
            log.warn(">>>> 数字人 {} 写入火山任务 ID 未命中 status=0 行, taskCode={}", digitalHumanId, taskCode);
        }
    }

    private String buildVideoPrompt(AssetDigitalHuman dh, String referenceImageUrl) {
        return doubaoProperties.resolveTextDhVideoPrompt(
                dh.getVideoPrompt(), dh.getVideoSpokenScript(), referenceImageUrl);
    }

    private int resolveDurationSeconds() {
        return doubaoProperties.getTextDhVideoDurationSeconds() != null
                ? doubaoProperties.getTextDhVideoDurationSeconds()
                : 15;
    }

    private String resolveVideoResolution() {
        return doubaoProperties.getResolvedTextDhVideoResolution();
    }

    /**
     * 刷新 updatedAt，重置补偿计时器（供 fireAsyncPollOnly 路径使用）。
     */
    public void refreshUpdatedAt(Long digitalHumanId) {
        digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .set(AssetDigitalHuman::getUpdatedAt, java.time.LocalDateTime.now()));
    }
}
