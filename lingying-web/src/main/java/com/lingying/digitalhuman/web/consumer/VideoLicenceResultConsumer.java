package com.lingying.digitalhuman.web.consumer;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.constants.SseTypeConstants;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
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
public class VideoLicenceResultConsumer {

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
        RTopic topic = redissonClient.getTopic(MqTopicConstants.TRAINING_VIDEO_LICENSE_RESULT);
        topic.addListener(String.class, (channel, payload) -> {
            if (StrUtil.isBlank(payload)) return;

            try {
                // 1. 反序列化任务端发来的结果消息
                VideoAuditNotifyMsg notifyMsg = JSON.parseObject(payload, VideoAuditNotifyMsg.class);
                String taskId = notifyMsg.getTaskId();
                String videoId = notifyMsg.getVideoId();
                Integer status = notifyMsg.getStatus();
                String reason = notifyMsg.getReason();
                String sseId = notifyMsg.getSseId();
                Long userId = notifyMsg.getUserId();
                boolean isSuccess = ObjUtil.equals(status, 1);

                if (StrUtil.isBlank(taskId)) {
                    log.warn(">>>> 收到无效的通知消息，缺少 taskId: {}", payload);
                    return;
                }
                if (userId == null && StrUtil.isBlank(sseId)) {
                    log.warn(">>>> 收到无效的通知消息，缺少 userId/sseId: {}", payload);
                    return;
                }

                GlobalSseMessage<VideoAuditNotifyMsg> msg;
                if (isSuccess) {
                    msg = GlobalSseMessage.success(taskId, notifyMsg);
                } else {
                    msg = GlobalSseMessage.fail(taskId, notifyMsg);
                }
                sseSessionManager.sendNotifyMessage(userId, sseId, SseTypeConstants.VIDEO_AUDIT_RESULT, JSON.toJSONString(msg));


                // 现在是前端和后端建立一个sse长连接，不再主动释放
                // 3. 尝试主动断开短期的状态连接，释放服务端内存
//                sseSessionManager.complete(taskId);

            } catch (Exception e) {
                log.error(">>>> 处理授权视频认证结果并推送 SSE 时发生异常, payload: {}", payload, e);
            }
        });

        log.info(">>>> SSE 广播结果订阅器已启动, 监听 Topic: {}", MqTopicConstants.TRAINING_VIDEO_LICENSE_RESULT);
    }
}