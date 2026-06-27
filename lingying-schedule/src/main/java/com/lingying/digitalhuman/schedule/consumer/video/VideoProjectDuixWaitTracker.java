package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * 视频作品 Duix 生视频异步等待在途标记（Redis，抗服务重启）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoProjectDuixWaitTracker {

    static final String KEY_PREFIX = "lingying:video-project:duix-wait:";
    /** 销售创作旧 key，读取时兼容迁移 */
    static final String LEGACY_KEY_PREFIX = "lingying:sales-creative:duix-wait:";

    private final RedissonClient redissonClient;
    private final DigitalHumanRoutingProperties digitalHumanRoutingProperties;

    public void markWaiting(Long projectId, String taskCode) {
        if (projectId == null || StrUtil.isBlank(taskCode)) {
            return;
        }
        DuixWaitState state = new DuixWaitState();
        state.setTaskCode(taskCode.trim());
        state.setMarkedAtEpochMs(Instant.now().toEpochMilli());
        bucket(projectId).set(JSON.toJSONString(state), waitTtl());
        legacyBucket(projectId).delete();
        log.info(">>>> 视频作品 Duix 等待标记已设置 projectId={} taskCode={} waitTtlHours={}",
                projectId, StrUtil.sub(taskCode, 0, 36),
                digitalHumanRoutingProperties.getVideoProjectDuixMaxWaitHours() + 2L);
    }

    public void refresh(Long projectId) {
        if (projectId == null) {
            return;
        }
        DuixWaitState state = readState(projectId);
        if (state == null) {
            return;
        }
        bucket(projectId).set(JSON.toJSONString(state), waitTtl());
    }

    public void clear(Long projectId) {
        clear(projectId, null);
    }

    public void clear(Long projectId, String reason) {
        if (projectId == null) {
            return;
        }
        boolean existed = bucket(projectId).isExists() || legacyBucket(projectId).isExists();
        bucket(projectId).delete();
        legacyBucket(projectId).delete();
        if (existed) {
            log.info(">>>> 视频作品 Duix 等待标记已清除 projectId={} reason={}",
                    projectId, StrUtil.blankToDefault(reason, "未说明"));
        }
    }

    public boolean isWaiting(Long projectId) {
        return projectId != null && (bucket(projectId).isExists() || legacyBucket(projectId).isExists());
    }

    public boolean isHardExpired(Long projectId) {
        DuixWaitState state = readState(projectId);
        if (state == null || state.getMarkedAtEpochMs() <= 0) {
            return false;
        }
        long maxWaitMs = Duration.ofHours(Math.max(1, digitalHumanRoutingProperties.getVideoProjectDuixMaxWaitHours()))
                .toMillis();
        return Instant.now().toEpochMilli() - state.getMarkedAtEpochMs() >= maxWaitMs;
    }

    public long resolveWaitAgeMinutes(Long projectId) {
        DuixWaitState state = readState(projectId);
        if (state == null || state.getMarkedAtEpochMs() <= 0) {
            return -1L;
        }
        long elapsedMs = Instant.now().toEpochMilli() - state.getMarkedAtEpochMs();
        return Math.max(0L, elapsedMs / 60_000L);
    }

    private DuixWaitState readState(Long projectId) {
        Object raw = bucket(projectId).get();
        if (raw == null) {
            raw = legacyBucket(projectId).get();
            if (raw != null) {
                DuixWaitState migrated = parseState(raw, projectId);
                if (migrated != null) {
                    bucket(projectId).set(JSON.toJSONString(migrated), waitTtl());
                    legacyBucket(projectId).delete();
                }
                return migrated;
            }
            return null;
        }
        return parseState(raw, projectId);
    }

    private DuixWaitState parseState(Object raw, Long projectId) {
        try {
            return JSON.parseObject(String.valueOf(raw), DuixWaitState.class);
        } catch (Exception e) {
            log.warn(">>>> 视频作品 Duix 等待标记解析失败 projectId={}", projectId, e);
            return null;
        }
    }

    private RBucket<String> bucket(Long projectId) {
        return redissonClient.getBucket(KEY_PREFIX + projectId);
    }

    private RBucket<String> legacyBucket(Long projectId) {
        return redissonClient.getBucket(LEGACY_KEY_PREFIX + projectId);
    }

    private Duration waitTtl() {
        int hours = Math.max(1, digitalHumanRoutingProperties.getVideoProjectDuixMaxWaitHours());
        return Duration.ofHours(hours + 2L);
    }

    @Data
    static class DuixWaitState {
        private String taskCode;
        private long markedAtEpochMs;
    }
}
