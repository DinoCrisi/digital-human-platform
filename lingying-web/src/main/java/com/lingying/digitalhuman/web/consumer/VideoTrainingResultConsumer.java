package com.lingying.digitalhuman.web.consumer;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.constants.SseTypeConstants;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.message.GlobalSseMessage;
import com.lingying.digitalhuman.core.mq.msg.VideoAuditNotifyMsg;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class VideoTrainingResultConsumer {

    @Resource
    private SseSessionManager sseSessionManager;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 服务启动后，订阅 Redis Pub/Sub 主题。
     * 解决集群模式下 SSE 长连接路由不到对应节点的问题。
     * 所有 Web 节点都会收到广播，各自匹配本地的 SSE 会话。
     *
     * @since: 2026/5/6
     */
    @PostConstruct
    public void init() {
        RTopic topic = redissonClient.getTopic(MqTopicConstants.TRAINING_VIDEO_RESULT);
        topic.addListener(String.class, (channel, payload) -> {
            if (StrUtil.isBlank(payload)) return;

            try {
                // 1. 反序列化任务端发来的结果消息
                VideoAuditNotifyMsg notifyMsg = JSON.parseObject(payload, VideoAuditNotifyMsg.class);
                String taskId = notifyMsg.getTaskId();
                String videoId = notifyMsg.getVideoId();
                Integer trainingStatus = notifyMsg.getTrainingStatus();
                String reason = notifyMsg.getReason();
                String reasonDetail = notifyMsg.getReasonDetail();
                String sseId = notifyMsg.getSseId();
                Long userId = notifyMsg.getUserId();
                boolean isSuccess = ObjUtil.equals(trainingStatus, 1);

                if (userId == null && StrUtil.isBlank(sseId)) {
                    log.warn(">>>> 收到无效的通知消息，缺少 userId/sseId: {}", payload);
                    return;
                }

                Long trainingVideoId = parseLongId(videoId);
                BizTraceContext.setTrainingOnly(trainingVideoId);
                try {
                FailReasonPayload failPayload = FailReasonCodec.fromAny(reason);
                String userReason = failPayload.getUserReason();
                String detail = StrUtil.blankToDefault(reasonDetail, failPayload.getSystemFailReason());
                if (isSuccess) {
                    log.info(">>>> 收到训练视频成功广播 trainingVideoId={}, taskId={}", videoId, taskId);
                } else {
                    log.warn(">>>> 收到训练视频失败广播 trainingVideoId={}, taskId={}, trainingStatus={}, "
                                    + "userReason={}, reasonDetail={}",
                            videoId, taskId, trainingStatus, userReason, StrUtil.subPre(detail, 300));
                }

                GlobalSseMessage<VideoAuditNotifyMsg> msg;
                if (isSuccess) {
                    msg = GlobalSseMessage.success(taskId, notifyMsg);
                } else {
                    msg = GlobalSseMessage.fail(taskId, notifyMsg);
                }
                sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.VIDEO_TRAINING_RESULT, JSON.toJSONString(msg));
                } finally {
                    BizTraceContext.clear();
                }

                // 现在是前端和后端建立一个sse长连接，不再主动释放
                // 3. 尝试主动断开短期的状态连接，释放服务端内存
//                sseSessionManager.complete(taskId);

            } catch (Exception e) {
                log.error(">>>> 处理授权视频认证结果并推送 SSE 时发生异常, payload: {}", payload, e);
            }
        });

        log.info(">>>> SSE 广播结果订阅器已启动, 监听 Topic: {}", MqTopicConstants.TRAINING_VIDEO_RESULT);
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