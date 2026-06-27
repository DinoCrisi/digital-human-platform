package com.lingying.digitalhuman.schedule.consumer.voice;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AudioSynthesis;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.mq.msg.AudioResultNotify;
import com.lingying.digitalhuman.core.mq.msg.AudioSynthesisTaskPayload;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.integration.digitalhuman.dto.GenerateAudioCommand;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.SubmitTaskResult;
import com.lingying.digitalhuman.schedule.service.IAudioSynthesisService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@Component
public class AudioTaskConsumers {

    @Value("${lingying.callback-url}")
    private String callbackUrl;

    @Resource
    private Executor mqConsumerExecutor;

    @Resource
    private IAudioSynthesisService audioSynthesisService;

    // 注入 Duix SDK
    @Resource
    private DigitalHumanIntegrationFacade digitalHumanIntegration;

    @Resource
    private RedissonClient redissonClient;

    @MqListener(topic = MqTopicConstants.AUDIO_SYNTHESIS_TASK, group = "audio-synthesis-group", batchSize = 10)
    public void handleAudioTask(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) return;

        log.info(">>>> 收到音频合成任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) continue;

            AudioSynthesisTaskPayload payload = JSON.parseObject(message.getPayload(), AudioSynthesisTaskPayload.class);

            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleTask(payload);

                    if (shouldAck) {
                        MqAck individualAck = (MqAck) message.getHeaders().get("ACK");
                        if (individualAck != null) {
                            individualAck.acknowledge();
                            log.info(">>>> 音频合成任务 {} 消费结束，已手动 ACK", payload.getSynthesisId());
                        }
                    } else {
                        log.warn(">>>> 音频合成任务 {} 处理未通过，拒绝 ACK，等待 MQ 重新投递", payload.getSynthesisId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 处理队列消息发生未知严重异常，拒绝 ACK", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            log.info(">>>> 本批次 {} 条音频任务执行调度完毕", messages.size());
        } catch (Exception e) {
            log.error("音频批处理异常", e);
        }
    }

    /**
     * 核心业务：处理单条音频合成任务
     */
    private boolean processSingleTask(AudioSynthesisTaskPayload payload) {
        Long synthesisId = payload.getSynthesisId();
        String sseId = payload.getSseId();
        BizTraceContext.setAudioSynth(String.valueOf(synthesisId), BizStep.AUDIO_SYNTH, null);

        try {
            AudioSynthesis synthesis = audioSynthesisService.getById(synthesisId);
            if (synthesis == null || !synthesis.getStatus().equals(0)) {
                log.warn(">>>> 音频任务 {} 状态不正确或不存在，跳过合成并 ACK", synthesisId);
                return true;
            }

            log.info(">>>> 开始向 Duix 提交音频合成任务, ID: {}", synthesisId);

            String sourceAudioUrl = synthesis.getSourceAudioUrl();
            String textContent = synthesis.getTextContent();

            if (StrUtil.isBlank(sourceAudioUrl) || StrUtil.isBlank(textContent)) {
                throw BusinessException.error("源音频URL或文案内容为空，无法执行合成任务");
            }

            String dhProviderCode = synthesis.getDhProviderCode();
            String dummyCallbackUrl = "%s/%s".formatted(callbackUrl,
                    "duix/audio-generate-result?sseId=%s&synthesisId=%s".formatted(
                            URLEncoder.encode(StrUtil.blankToDefault(sseId, ""), StandardCharsets.UTF_8), synthesisId
                    ));
            GenerateAudioCommand command = GenerateAudioCommand.builder()
                    .referenceAudioUrl(sourceAudioUrl)
                    .text(textContent)
                    .callbackUrl(dummyCallbackUrl)
                    .build();
            log.info("音频任务请求参数：%s".formatted(JSON.toJSONString(command)));

            IntegrationResult<SubmitTaskResult> generateResult =
                    digitalHumanIntegration.generateAudio(dhProviderCode, command);
            String audioId = generateResult.requireData("音频任务提交失败").getTaskId();

            if (StrUtil.isEmpty(audioId)) {
                throw BusinessException.error("音频任务第三方未返回有效 audioId");
            }
            log.info(">>>> 音频合成任务提交成功, 本地ID: {}, 第三方任务 audioId: {}", synthesisId, audioId);

            return true; // 完整成功，ACK 消息

        } catch (BusinessException | IOException | DataIntegrityViolationException be) {
            // 业务异常（参数错、接口返回错等），直接标记失败，不再重试
            log.error(">>>> 音频合成提交任务发生业务异常, ID: {}", synthesisId, be);
            return handleFailure(synthesisId, sseId, be.getMessage());

        } catch (Exception e) {
            // 系统异常（网络、IO等），保留消息待重试
            log.error(">>>> 音频合成提交发生系统网络/读写异常，准备重试, ID: {}", synthesisId, e);
            return false;
        } finally {
            BizTraceContext.clear();
        }
    }

    /**
     * 处理失败状态的落库和通知
     */
    private boolean handleFailure(Long synthesisId, String sseId, String errorMsg) {
        FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(errorMsg);
        String userReason = failPayload.getUserReason();
        String systemFailReason = failPayload.getSystemFailReason();
        try {
            AudioSynthesis synthesis = audioSynthesisService.getById(synthesisId);
            Long userId = synthesis != null ? synthesis.getUserId() : null;

            audioSynthesisService.update(new LambdaUpdateWrapper<AudioSynthesis>()
                    .set(AudioSynthesis::getStatus, 2) // 2-失败
                    .set(AudioSynthesis::getErrorMsg, systemFailReason)
                    .eq(AudioSynthesis::getId, synthesisId)
                    .eq(AudioSynthesis::getStatus, 0)
            );

            if (SseNotifyTargets.canPush(userId, sseId)) {
                AudioResultNotify audioResultNotify = new AudioResultNotify();
                audioResultNotify.setStatus(2);
                audioResultNotify.setReason(userReason);
                audioResultNotify.setReasonDetail(systemFailReason);
                audioResultNotify.setUserId(userId);
                audioResultNotify.setSseId(sseId);
                audioResultNotify.setTaskId(String.valueOf(synthesisId));

                redissonClient.getTopic(MqTopicConstants.AUDIO_SYNTHESIS_RESULT).publish(JSON.toJSONString(audioResultNotify));
                log.warn(">>>> 音频合成 {} 失败已广播 SSE userReason={}, detail={}", synthesisId,
                        userReason, ScheduleLogUtils.truncate(systemFailReason, 200));
            }
            return true;
        } catch (Exception dbEx) {
            log.error(">>>> 更新音频失败状态和推送通知时发生严重异常！", dbEx);
            return false;
        }
    }
}