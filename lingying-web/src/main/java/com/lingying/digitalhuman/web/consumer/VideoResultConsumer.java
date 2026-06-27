package com.lingying.digitalhuman.web.consumer;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.constants.SseTypeConstants;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.message.GlobalSseMessage;
import com.lingying.digitalhuman.core.message.VideoResultSseMessage;
import com.lingying.digitalhuman.core.mq.msg.VideoResultNotifyMsg;
import com.lingying.digitalhuman.common.trace.BizRootType;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.util.VideoProjectTimeDisplay;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 接收视频生成结果（包括成功的回调结果和拦截的失败结果）
 * @since: 2026/5/14
 */
@Slf4j
@Component
public class VideoResultConsumer {

    @Resource
    private SseSessionManager sseSessionManager;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 订阅 Redis Pub/Sub 主题，用于接收全局广播的视频生成结果
     * 并将其推送至请求发起方的 SSE 长连接。
     */
    @PostConstruct
    public void init() {
        RTopic topic = redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT);
        topic.addListener(String.class, (channel, payload) -> {
            if (StrUtil.isBlank(payload)) return;
            try {
                VideoResultNotifyMsg notifyMsg = JSON.parseObject(payload, VideoResultNotifyMsg.class);
                String taskId = notifyMsg.getTaskId();
                String sseId = notifyMsg.getSseId();
                Long userId = notifyMsg.getUserId();
                Integer status = notifyMsg.getStatus();

                if (StrUtil.isBlank(taskId) || (userId == null && StrUtil.isBlank(sseId))) {
                    log.warn(">>>> 收到无效的视频生成通知消息，缺少 taskId 或 userId/sseId");
                    return;
                }

                FailReasonPayload failPayload = FailReasonCodec.fromAny(notifyMsg.getReason());
                String userReason = failPayload.getUserReason();
                String reasonDetail = StrUtil.blankToDefault(
                        notifyMsg.getReasonDetail(),
                        failPayload.getSystemFailReason());

                Long projectIdForTrace = parseProjectId(taskId);
                if (projectIdForTrace != null) {
                    BizTraceContext.setProject(BizRootType.VIDEO_PROJECT, projectIdForTrace, BizStep.SSE_NOTIFY);
                }
                try {
                // 组装 SSE 的 payload 内容
                VideoResultSseMessage sseMessage = new VideoResultSseMessage();
                sseMessage.setVideoProjectId(taskId);
                sseMessage.setStatus(status);
                sseMessage.setReason(userReason);
                sseMessage.setReasonDetail(reasonDetail);

                sseMessage.setVideoUrl(notifyMsg.getVideoUrl());
                sseMessage.setGeneratorStartTime(notifyMsg.getGeneratorStartTime());
                if (status != null && status == 0) {
                    sseMessage.setGeneratorTotalTime(
                            VideoProjectTimeDisplay.resolveGeneratorTotalSeconds(notifyMsg.getGeneratorTotalTime()));
                } else {
                    sseMessage.setGeneratorTotalTime(notifyMsg.getGeneratorTotalTime());
                }

                if (status != null && status == 2) {
                    log.warn(">>>> 收到视频生成失败广播 projectId={}, userReason={}, reasonDetail={}",
                            taskId, userReason, StrUtil.subPre(reasonDetail, 300));
                } else {
                    log.info(">>>> 收到视频生成广播结果 projectId={}, status={}", taskId, status);
                }

                // 只要状态是 0(生成中) 或 1(已完成)，我们都包装在 success 结构下推送
                boolean isBizSuccess = (status != null && (status == 1 || status == 0));

                if (isBizSuccess) {
                    sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.VIDEO_GEN_RESULT, JSON.toJSONString(GlobalSseMessage.success(taskId, sseMessage)));
                } else {
                    sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.VIDEO_GEN_RESULT, JSON.toJSONString(GlobalSseMessage.fail(taskId, sseMessage)));
                }
                } finally {
                    BizTraceContext.clear();
                }

            } catch (Exception e) {
                log.error(">>>> 处理视频生成结果并推送 SSE 时发生异常, payload: {}", payload, e);
            }
        });

        log.info(">>>> SSE 视频生成结果广播订阅器已启动, 监听 Topic: {}", MqTopicConstants.VIDEO_FAST_GENERATION_RESULT);
    }

    private static Long parseProjectId(String taskId) {
        if (StrUtil.isBlank(taskId)) {
            return null;
        }
        try {
            return Long.parseLong(taskId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}