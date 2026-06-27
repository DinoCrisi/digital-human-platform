package com.lingying.digitalhuman.web.consumer;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.constants.SseTypeConstants;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.lingying.digitalhuman.core.message.GlobalSseMessage;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.mq.msg.TextGenImageNotifyMsg;
import com.lingying.digitalhuman.web.support.SseNotifyLogSupport;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 订阅文生图结果 Redis 广播，推送 SSE 至前端
 */
@Slf4j
@Component
public class TextGenImageResultConsumer {

    private static final int STATUS_SUCCESS = 1;

    @Resource
    private SseSessionManager sseSessionManager;

    @Resource
    private RedissonClient redissonClient;

    @PostConstruct
    public void init() {
        RTopic topic = redissonClient.getTopic(MqTopicConstants.TEXT_GEN_IMAGE_RESULT);
        topic.addListener(String.class, (channel, payload) -> {
            if (StrUtil.isBlank(payload)) {
                return;
            }
            try {
                TextGenImageNotifyMsg notifyMsg = JSON.parseObject(payload, TextGenImageNotifyMsg.class);
                String sseId = notifyMsg.getSseId();
                Long userId = notifyMsg.getUserId();
                String taskId = notifyMsg.getTaskId();
                if (StrUtil.isBlank(taskId) || (userId == null && StrUtil.isBlank(sseId))) {
                    log.warn(">>>> 文生图结果缺少 taskId 或 userId/sseId: {}", payload);
                    return;
                }

                boolean isSuccess = ObjUtil.equals(notifyMsg.getStatus(), STATUS_SUCCESS);
                Long imgTaskId = parseLongId(taskId);
                if (imgTaskId != null) {
                    BizTraceContext.setTextGenImage(imgTaskId, BizStep.SSE_NOTIFY);
                }
                try {
                    GlobalSseMessage<TextGenImageNotifyMsg> msg = isSuccess
                            ? GlobalSseMessage.success(taskId, notifyMsg)
                            : GlobalSseMessage.fail(taskId, notifyMsg);
                    sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.TEXT_GEN_IMAGE_RESULT,
                            JSON.toJSONString(msg));
                    if (isSuccess) {
                        log.info(">>>> 文生图结果已推送 SSE, taskId={}", taskId);
                    } else {
                        SseNotifyLogSupport.ResolvedFailReason fail = SseNotifyLogSupport.resolve(
                                notifyMsg.getReason(), null);
                        log.warn(">>>> 文生图失败广播 taskId={}, userReason={}, reasonDetail={}",
                                taskId, fail.userReason(), SseNotifyLogSupport.truncateDetail(fail.reasonDetail()));
                    }
                } finally {
                    BizTraceContext.clear();
                }
            } catch (Exception e) {
                log.error(">>>> 处理文生图结果 SSE 推送异常, payload: {}", payload, e);
            }
        });
        log.info(">>>> 文生图结果 SSE 订阅已启动, topic={}", MqTopicConstants.TEXT_GEN_IMAGE_RESULT);
    }

    private static Long parseLongId(String id) {
        if (StrUtil.isBlank(id)) {
            return null;
        }
        try {
            return Long.parseLong(id.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
