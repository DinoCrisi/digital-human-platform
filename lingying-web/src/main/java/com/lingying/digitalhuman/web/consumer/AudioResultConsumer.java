package com.lingying.digitalhuman.web.consumer;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.constants.SseTypeConstants;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.lingying.digitalhuman.core.message.AudioResultSseMessage;
import com.lingying.digitalhuman.core.message.GlobalSseMessage;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.mq.msg.AudioResultNotify;
import com.lingying.digitalhuman.web.support.SseNotifyLogSupport;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 接收音频生成结果（包括成功的回调结果和拦截的失败结果）
 *
 * @since: 2026/5/14
 */
@Slf4j
@Component
public class AudioResultConsumer {

    @Resource
    private SseSessionManager sseSessionManager;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 订阅 Redis Pub/Sub 主题，用于接收全局广播的音频合成结果
     * 并将其推送至请求发起方的 SSE 长连接。
     */
    @PostConstruct
    public void init() {
        RTopic topic = redissonClient.getTopic(MqTopicConstants.AUDIO_SYNTHESIS_RESULT);
        topic.addListener(String.class, (channel, payload) -> {
            if (StrUtil.isBlank(payload)) return;
            try {
                AudioResultNotify notifyMsg = JSON.parseObject(payload, AudioResultNotify.class);
                String taskId = notifyMsg.getTaskId();
                String sseId = notifyMsg.getSseId();
                Long userId = notifyMsg.getUserId();
                Integer status = notifyMsg.getStatus();

                if (StrUtil.isBlank(taskId) || (userId == null && StrUtil.isBlank(sseId))) {
                    log.warn(">>>> 收到无效的音频合成通知消息，缺少 taskId 或 userId/sseId");
                    return;
                }

                AudioResultSseMessage sseMessage = new AudioResultSseMessage();
                sseMessage.setStatus(status);
                sseMessage.setResultAudioUrl(notifyMsg.getResultAudioUrl());
                SseNotifyLogSupport.ResolvedFailReason fail = SseNotifyLogSupport.resolve(
                        notifyMsg.getReason(), notifyMsg.getReasonDetail());
                sseMessage.setReason(fail.userReason());
                sseMessage.setDuration(notifyMsg.getDuration());

                BizTraceContext.setAudioSynth(taskId, BizStep.SSE_NOTIFY, null);
                try {
                if (status != null && status == 2) {
                    log.warn(">>>> 收到音频合成失败广播 taskId={}, userReason={}, reasonDetail={}",
                            taskId, fail.userReason(), SseNotifyLogSupport.truncateDetail(fail.reasonDetail()));
                } else {
                    log.info(">>>> 收到音频合成广播结果 taskId={}, status={}", taskId, status);
                }

                boolean isBizSuccess = (status != null && (status == 1 || status == 0));

                if (isBizSuccess) {
                    sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.VOICE_GEN_RESULT, JSON.toJSONString(GlobalSseMessage.success(taskId, sseMessage)));
                } else {
                    sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.VOICE_GEN_RESULT, JSON.toJSONString(GlobalSseMessage.fail(taskId, sseMessage)));
                }
                } finally {
                    BizTraceContext.clear();
                }

            } catch (Exception e) {
                log.error(">>>> 处理音频合成结果并推送 SSE 时发生异常, payload: {}", payload, e);
            }
        });

        log.info(">>>> SSE 音频合成结果广播订阅器已启动, 监听 Topic: {}", MqTopicConstants.AUDIO_SYNTHESIS_RESULT);
    }
}