package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoResultNotifyMsg;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 视频作品卡住补偿：SSE 通知封装（与 Consumer 失败广播一致）。
 */
@Slf4j
@Component
public class VideoProjectStuckNotifySupport {

    @Resource
    private RedissonClient redissonClient;

    public void publishFailure(Long projectId, Long userId, String sseId, FailReasonPayload failPayload) {
        if (failPayload == null || !SseNotifyTargets.canPush(userId, sseId)) {
            return;
        }
        try {
            VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
            notify.setStatus(2);
            notify.setReason(failPayload.getUserReason());
            notify.setReasonDetail(failPayload.getSystemFailReason());
            notify.setUserId(userId);
            notify.setSseId(sseId);
            notify.setTaskId(String.valueOf(projectId));
            redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                    .publish(JSON.toJSONString(notify));
            log.info(">>>> 作品 {} 补偿失败已广播 SSE userReason={}, reasonDetail={}",
                    projectId, failPayload.getUserReason(),
                    cn.hutool.core.util.StrUtil.subPre(failPayload.getSystemFailReason(), 200));
        } catch (Exception e) {
            log.warn(">>>> 作品 {} 补偿失败广播异常", projectId, e);
        }
    }

    public void publishSuccess(Long projectId, Long userId, String sseId, String videoUrl) {
        if (!SseNotifyTargets.canPush(userId, sseId)) {
            return;
        }
        try {
            VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
            notify.setStatus(1);
            notify.setVideoUrl(videoUrl);
            notify.setUserId(userId);
            notify.setSseId(sseId);
            notify.setTaskId(String.valueOf(projectId));
            redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                    .publish(JSON.toJSONString(notify));
            log.info(">>>> 作品 {} 补偿成功已广播 SSE", projectId);
        } catch (Exception e) {
            log.warn(">>>> 作品 {} 补偿成功广播异常", projectId, e);
        }
    }
}
