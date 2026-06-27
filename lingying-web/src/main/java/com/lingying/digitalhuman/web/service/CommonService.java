package com.lingying.digitalhuman.web.service;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lingying.digitalhuman.common.enums.CopywritingTypeEnum;
import com.lingying.digitalhuman.common.enums.PromptDictTypeEnum;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.lingying.digitalhuman.core.dto.AICopywritingCreationDto;
import com.lingying.digitalhuman.core.dto.AssetImgTaskDto;
import com.lingying.digitalhuman.core.dto.DouyingCrawlDataDto;
import com.lingying.digitalhuman.core.dto.TextGenImageDto;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.message.AICopywritingSseMsg;
import com.lingying.digitalhuman.core.message.GlobalSseMessage;
import com.lingying.digitalhuman.core.vo.AssetImgTaskVo;
import com.lingying.digitalhuman.core.vo.AssetsCountVo;
import com.lingying.digitalhuman.core.vo.DouyinVideoData;
import com.lingying.digitalhuman.integration.ai.facade.AiIntegrationFacade;
import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;
import com.lingying.digitalhuman.web.utils.CopywritingUtils;
import com.lingying.digitalhuman.web.utils.DouyinScraper;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.reactivex.disposables.Disposable;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * 通用服务
 */
@Slf4j
@Service
public class CommonService {

    @Resource
    AiIntegrationFacade aiIntegrationFacade;
    @Resource
    DoubaoProperties doubaoProperties;
    @Resource
    IPromptDictService promptDictService;
    @Resource
    SseSessionManager sseSessionManager;
    @Resource
    IAssetImgService assetImgService;
    @Resource
    @Qualifier("copyPolishExecutor")
    Executor copyPolishExecutor;
    @Resource
    IAssetTrainingVideoService trainingVideoService;
    @Resource
    IVideoProjectService videoProjectService;
    @Resource
    IAssetDigitalHumanService digitalHumanService;
    @Resource
    IAssetVoiceService assetVoiceService;
    @Resource
    TaskQueueService taskQueueService;

    public AssetsCountVo assetCount() {
        Long userId = SecurityUtils.getUserId();
        long trainingVideoCount = trainingVideoService.countByUserWithExistingFolder(userId);
        long videoProjectCount = videoProjectService.count(new LambdaQueryWrapper<VideoProject>()
                .eq(VideoProject::getUserId, userId)
        );
        long digitalHumanCount = digitalHumanService.count(new LambdaQueryWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getUserId, userId)
        );
        long voiceCount = assetVoiceService.count(new LambdaQueryWrapper<AssetVoice>()
                .eq(AssetVoice::getUserId, userId)
        );
        return new AssetsCountVo().setVideoProjectCount(videoProjectCount)
                .setTrainingVideoCount(trainingVideoCount)
                .setDigitalHumanCount(digitalHumanCount)
                .setVoiceCount(voiceCount);
    }

    /**
     * 提交文生图异步任务，返回图片任务 ID
     */
    public String textGenImage(TextGenImageDto info) {
        return assetImgService.submitTextGenImage(info);
    }

    /**
     * 轮询文生图任务状态
     */
    public AssetImgTaskVo imageTask(AssetImgTaskDto info) {
        return assetImgService.getImageTask(info.getId());
    }

    /**
     * 利用响应式编程直接返回 Flux 数据流。
     */
    public Flux<String> streamCopywriting(AICopywritingCreationDto info) {
        if (!aiIntegrationFacade.isChatAvailable()) {
            return Flux.error(BusinessException.error("豆包 AI 服务未配置，请检查 integration.doubao.api-key 与 integration.ai.provider"));
        }

        CopywritingTypeEnum copyType = CopywritingUtils.validateAndResolveType(info);

        String industryPrompt = promptDictService.requirePromptValue(info.getIndustryId(), PromptDictTypeEnum.INDUSTRY);
        String scenePrompt = promptDictService.requirePromptValue(info.getSceneId(), PromptDictTypeEnum.VIDEO_SCENE);
        String toneStylePrompt = null;
        if (copyType == CopywritingTypeEnum.VIRAL_IMITATION) {
            toneStylePrompt = promptDictService.requirePromptValue(
                    info.getToneStyle(), PromptDictTypeEnum.TONE_STYLE);
        }

        int count = info.getNum();
        Long userId = SecurityUtils.getUserId();
        Long reservationId = IdWorker.getId();
        String taskId = String.valueOf(reservationId);

        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.COPYWRITING, reservationId, 1,
                TmpFeatureCodeEnum.COPYWRITING_CODE);

        String systemPrompt = CopywritingUtils.resolveSystemPrompt(doubaoProperties, count, copyType);
        String userPrompt = CopywritingUtils.buildUserPrompt(
                copyType,
                industryPrompt,
                scenePrompt,
                info.getVideoIdea(),
                toneStylePrompt,
                info.getOriginTxt(),
                count);

        String logLabel = copyType == CopywritingTypeEnum.VIRAL_IMITATION ? "爆款文案仿写" : "文案创作";
        log.info(">>>> 用户 {} 提交响应式{}, type={}, taskId={}, count={}",
                userId, logLabel, copyType.getCode(), taskId, count);

        // 使用 Flux.create 桥接底层 RxJava 流，并保持原有的数据处理结构
        return Flux.create(sink -> {
            StringBuilder buffer = new StringBuilder(); // 解决问题三：不需要 AtomicReference

            Disposable disposable = aiIntegrationFacade.streamChatReactive(null, systemPrompt, userPrompt, logLabel)
                    .subscribe(
                            // 1. 处理增量 Delta（解决问题二：统一格式）
                            delta -> {
                                buffer.append(delta);
                                AICopywritingSseMsg payload = AICopywritingSseMsg.delta(delta);
                                sink.next(JSON.toJSONString(GlobalSseMessage.success(taskId, payload)));
                            },
                            // 2. 处理异常
                            error -> {
                                FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                                        error.getMessage(), FailReasonDomain.COPYWRITING);
                                log.error(">>>> 响应式文案创作流异常, taskId={}, detail={}",
                                        taskId, failPayload.getSystemFailReason(), error);
                                taskQueueService.settle(TaskQueueTypes.COPYWRITING, reservationId, false);
                                AICopywritingSseMsg payload = AICopywritingSseMsg.error(failPayload.getUserReason());
                                sink.next(JSON.toJSONString(GlobalSseMessage.fail(taskId, payload)));
                                sink.complete(); // 用正常下发特定错误格式替代抛出系统异常，前端好解析
                            },
                            // 3. 处理完成 (OnComplete)
                            () -> {
                                List<String> copywritings = CopywritingUtils.splitCopywritings(buffer.toString());
                                if (copywritings.isEmpty()) {
                                    taskQueueService.settle(TaskQueueTypes.COPYWRITING, reservationId, false);
                                    AICopywritingSseMsg payload = AICopywritingSseMsg.error("AI 未返回有效文案");
                                    sink.next(JSON.toJSONString(GlobalSseMessage.fail(taskId, payload)));
                                } else {
                                    taskQueueService.settle(TaskQueueTypes.COPYWRITING, reservationId, true);
                                    AICopywritingSseMsg payload = AICopywritingSseMsg.complete(copywritings);
                                    sink.next(JSON.toJSONString(GlobalSseMessage.success(taskId, payload)));
                                    log.info(">>>> 响应式文案创作完成, taskId={}, count={}", taskId, copywritings.size());
                                }
                                sink.complete(); // 解决问题四：安全优雅地关闭当前 HTTP 连接
                            }
                    );

            // 如果前端用户觉得生成太慢，关掉了弹窗或页面，这里会立刻捕捉到。
            // 自动断开底层 RxJava 的大模型请求，避免继续生成浪费大量 Token 费用！
            sink.onCancel(() -> {
                log.warn(">>>> 前端主动断开文案创作请求, 立刻停止生成节约成本, taskId={}", taskId);
                taskQueueService.settle(TaskQueueTypes.COPYWRITING, reservationId, false);
                if (!disposable.isDisposed()) {
                    disposable.dispose();
                }
            });
        });
    }

    /**
     * 抖音视频数据爬取
     * @param:
     * @since: 2026/5/21
     */
    public DouyinVideoData douyingCrawlData(@Valid DouyingCrawlDataDto info) {
        return DouyinScraper.fetchVideoData(info.getVideoUrl());
    }

    /**
     * 提取视频文案：响应式直接返回 Flux 数据流
     */
    public Flux<String> streamVideoCopywriting(DouyingCrawlDataDto info) {
        if (!aiIntegrationFacade.isChatAvailable()) {
            return Flux.error(BusinessException.error("豆包 AI 服务未配置，请检查 integration.doubao.api-key 与 integration.ai.provider"));
        }

        String taskId = UUID.randomUUID().toString().replace("-", "");
        Long userId = SecurityUtils.getUserId();

        // 重新回调到能触发它【联网插件】的语句，但极度强化“逐字稿全文”约束
        String systemPrompt = """
                你是一个专业的视频内容提取助手。用户会提供一个视频的URL，你需要尽可能准确地提取并解析视频中的口播文案。
                【强制提取要求】
                请务必输出100%完整的“逐字稿”全文！无论视频多长，必须一字不落地将视频里的所有话全部提取并输出。
                绝对不允许概括、不允许总结大意、不允许省略跳过！只输出提取出的文案内容全文，不要带任何多余的解释。
                """;

        // 配合 System Prompt，以不可抗拒的指令要求输出全部内容
        String userPrompt = "请完整解析以下视频URL，并一字不漏地提取里面的全部口播原声台词，必须输出完整的全文逐字稿：\n" + info.getVideoUrl();

        log.info(">>>> 用户 {} 提交提取视频文案任务, taskId={}, url={}", userId, taskId, info.getVideoUrl());

        return Flux.create(sink -> {
            StringBuilder buffer = new StringBuilder();

            Disposable disposable = aiIntegrationFacade.streamChatReactive(null, systemPrompt, userPrompt, "提取视频文案")
                    .subscribe(
                            // 1. 处理增量 Delta
                            delta -> {
                                buffer.append(delta);
                                AICopywritingSseMsg payload = AICopywritingSseMsg.delta(delta);
                                sink.next(JSON.toJSONString(GlobalSseMessage.success(taskId, payload)));
                            },
                            // 2. 处理异常
                            error -> {
                                log.error(">>>> 响应式提取视频文案流异常, taskId={}", taskId, error);
                                String errorMsg = error instanceof BusinessException ? error.getMessage() : "提取视频文案失败";
                                AICopywritingSseMsg payload = AICopywritingSseMsg.error(errorMsg);
                                sink.next(JSON.toJSONString(GlobalSseMessage.fail(taskId, payload)));
                                sink.complete();
                            },
                            // 3. 处理完成 (OnComplete)
                            () -> {
                                String resultText = buffer.toString().trim();
                                if (StrUtil.isBlank(resultText)) {
                                    AICopywritingSseMsg payload = AICopywritingSseMsg.error("AI 未能提取到有效文案");
                                    sink.next(JSON.toJSONString(GlobalSseMessage.fail(taskId, payload)));
                                } else {
                                    // 对于提取文案，通常只有一段完整的内容，这里我们把它包装成一个单元素的列表以复用前端的 complete 逻辑
                                    AICopywritingSseMsg payload = AICopywritingSseMsg.complete(List.of(resultText));
                                    sink.next(JSON.toJSONString(GlobalSseMessage.success(taskId, payload)));
                                    log.info(">>>> 响应式提取视频文案完成, taskId={}, length={}", taskId, resultText.length());
                                }
                                sink.complete();
                            }
                    );

            sink.onCancel(() -> {
                log.warn(">>>> 前端主动断开提取视频文案请求, taskId={}", taskId);
                if (!disposable.isDisposed()) {
                    disposable.dispose();
                }
            });
        });
    }
}