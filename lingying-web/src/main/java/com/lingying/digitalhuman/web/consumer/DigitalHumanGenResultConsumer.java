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
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanGenNotifyMsg;
import com.lingying.digitalhuman.web.support.SseNotifyLogSupport;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 订阅数字人生成结果 Redis 广播，推送 SSE 至前端
 */
@Slf4j
@Component
public class DigitalHumanGenResultConsumer {

    @Resource
    private SseSessionManager sseSessionManager;

    @Resource
    private RedissonClient redissonClient;

    @PostConstruct
    public void init() {
        RTopic topic = redissonClient.getTopic(MqTopicConstants.VIDEO_GEN_DH_RESULT);
        topic.addListener(String.class, (channel, payload) -> {
            if (StrUtil.isBlank(payload)) {
                return;
            }
            try {
                DigitalHumanGenNotifyMsg notifyMsg = JSON.parseObject(payload, DigitalHumanGenNotifyMsg.class);
                String sseId = notifyMsg.getSseId();
                Long userId = notifyMsg.getUserId();
                String taskId = notifyMsg.getTaskId();
                if (StrUtil.isBlank(taskId) || (userId == null && StrUtil.isBlank(sseId))) {
                    log.warn(">>>> 数字人生成结果缺少 taskId 或 userId/sseId: {}", payload);
                    return;
                }

                boolean isSuccess = ObjUtil.equals(notifyMsg.getStatus(), 1);
                if (notifyMsg.getDigitalHumanId() != null) {
                    BizTraceContext.setDigitalHuman(notifyMsg.getDigitalHumanId(), BizStep.SSE_NOTIFY);
                }
                try {
                GlobalSseMessage<DigitalHumanGenNotifyMsg> msg = isSuccess
                        ? GlobalSseMessage.success(taskId, notifyMsg)
                        : GlobalSseMessage.fail(taskId, notifyMsg);

                sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.DH_GEN_RESULT, JSON.toJSONString(msg));
                if (isSuccess) {
                    log.info(">>>> 数字人生成结果已推送 SSE, taskId={}, digitalHumanId={}",
                            taskId, notifyMsg.getDigitalHumanId());
                } else {
                    SseNotifyLogSupport.ResolvedFailReason fail = SseNotifyLogSupport.resolve(
                            notifyMsg.getReason(), null);
                    log.warn(">>>> 数字人生成失败广播 taskId={}, digitalHumanId={}, userReason={}, reasonDetail={}",
                            taskId, notifyMsg.getDigitalHumanId(), fail.userReason(),
                            SseNotifyLogSupport.truncateDetail(fail.reasonDetail()));
                }
                } finally {
                    BizTraceContext.clear();
                }
            } catch (Exception e) {
                log.error(">>>> 处理数字人生成结果 SSE 推送异常, payload: {}", payload, e);
            }
        });
        log.info(">>>> 数字人生成结果 SSE 订阅已启动, topic={}", MqTopicConstants.VIDEO_GEN_DH_RESULT);
    }
}
