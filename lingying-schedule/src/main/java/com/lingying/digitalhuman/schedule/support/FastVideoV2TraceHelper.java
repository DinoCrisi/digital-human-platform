package com.lingying.digitalhuman.schedule.support;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.trace.BizRootType;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2PendingPayload;
import org.redisson.api.RedissonClient;

/**
 * 从 Redis pending 解析 fast-v2 的 projectId，并挂载 MDC。
 */
public final class FastVideoV2TraceHelper {

    private FastVideoV2TraceHelper() {
    }

    public static Long resolveProjectId(RedissonClient redissonClient, Long trainingVideoId) {
        if (redissonClient == null || trainingVideoId == null) {
            return null;
        }
        try {
            String raw = redissonClient.<String>getBucket(
                    MqTopicConstants.redisFastVideoV2PendingKey(trainingVideoId)).get();
            if (StrUtil.isBlank(raw)) {
                return null;
            }
            FastVideoV2PendingPayload pending = JSON.parseObject(raw, FastVideoV2PendingPayload.class);
            return pending != null ? pending.getProjectId() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void applyTrainingTrace(RedissonClient redissonClient, Long trainingVideoId) {
        Long projectId = resolveProjectId(redissonClient, trainingVideoId);
        if (projectId != null) {
            BizTraceContext.set(BizRootType.FAST_VIDEO_V2, projectId, BizStep.TRAINING, trainingVideoId);
        } else {
            BizTraceContext.setTrainingOnly(trainingVideoId);
        }
    }

    public static void applyResumeTrace(Long projectId, Long trainingVideoId) {
        if (projectId != null) {
            BizTraceContext.set(BizRootType.FAST_VIDEO_V2, projectId, BizStep.TRAINING_DONE_RESUME, trainingVideoId);
        } else if (trainingVideoId != null) {
            BizTraceContext.setTrainingOnly(trainingVideoId);
        }
    }
}
