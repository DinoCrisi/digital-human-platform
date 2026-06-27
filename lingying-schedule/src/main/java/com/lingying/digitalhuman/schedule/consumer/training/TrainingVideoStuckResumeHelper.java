package com.lingying.digitalhuman.schedule.consumer.training;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.TrainingVideoEnum;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.LicenseTaskPayload;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 训练视频长时间 trainingStatus=0：集群安全的 MQ 重投（防抖 + 次数上限 + 乐观刷新 updatedAt）。
 */
@Slf4j
@Component
public class TrainingVideoStuckResumeHelper {

    private static final String DEBOUNCE_PREFIX = "lingying:training-video:compensate-debounce:";
    private static final String ATTEMPT_PREFIX = "lingying:training-video:compensate-attempt:";

    @Resource
    private IAssetTrainingVideoService assetTrainingVideoService;
    @Resource
    private MqProducer mqProducer;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private DigitalHumanRoutingProperties digitalHumanRoutingProperties;

    /**
     * @return true 表示已处理或已达上限；false 表示跳过（防抖/状态已变/配置关闭）
     */
    public boolean tryCompensate(AssetTrainingVideo video) {
        if (!digitalHumanRoutingProperties.isTrainingVideoAutoCompensateEnabled()) {
            log.debug(">>>> 训练视频 {} 自动补偿已关闭", video.getId());
            return false;
        }
        Long videoId = video.getId();
        int debounceSeconds = Math.max(30, digitalHumanRoutingProperties.getTrainingVideoCompensateDebounceSeconds());
        if (redissonClient.getBucket(DEBOUNCE_PREFIX + videoId).isExists()) {
            log.debug(">>>> 训练视频 {} 补偿重投防抖跳过", videoId);
            return false;
        }

        int maxAttempts = Math.max(1, digitalHumanRoutingProperties.getTrainingVideoAutoCompensateMaxAttempts());
        RAtomicLong counter = redissonClient.getAtomicLong(ATTEMPT_PREFIX + videoId);
        long attempts = counter.incrementAndGet();
        counter.expire(Duration.ofDays(1));
        log.info(">>>> 训练视频 {} 补偿尝试计数 {}/{}", videoId, attempts, maxAttempts);
        if (shouldStopAutoCompensate(attempts, maxAttempts)) {
            log.warn(">>>> 训练视频 {} 自动补偿已达上限 {}/{}，停止重投", videoId, attempts, maxAttempts);
            return true;
        }

        normalizeLegacyAuthorizingStatus(videoId);
        try {
            dispatchTrainingMq(video);
            boolean touched = assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                    .eq(AssetTrainingVideo::getId, videoId)
                    .eq(AssetTrainingVideo::getTrainingStatus, 0)
                    .set(AssetTrainingVideo::getUpdatedAt, LocalDateTime.now()));
            if (!touched) {
                log.warn(">>>> 训练视频 {} 补偿 MQ 已投递但状态已变更", videoId);
                return false;
            }
            // 不删除计数器，让它累积，超过 maxAttempts 后会停止重试
            redissonClient.getBucket(DEBOUNCE_PREFIX + videoId)
                    .set("1", Duration.ofSeconds(debounceSeconds));
            log.info(">>>> 训练视频 {} 补偿已重投 topic={}, attempt={}/{}",
                    videoId, MqTopicConstants.TRAINING_VIDEO_TASK, attempts, maxAttempts);
            return true;
        } catch (Exception e) {
            log.error(">>>> 训练视频 {} 补偿重投 MQ 失败", videoId, e);
            return false;
        }
    }

    static boolean shouldStopAutoCompensate(long attempts, int maxAttempts) {
        return attempts > Math.max(1, maxAttempts);
    }

    /**
     * 未训练且可训练；跳过授权失败（历史数据）与无视频地址记录。
     */
    public static boolean isEligibleForCompensate(AssetTrainingVideo video) {
        if (video == null || !Objects.equals(video.getTrainingStatus(), 0)) {
            return false;
        }
        if (Objects.equals(video.getStatus(), TrainingVideoEnum.AUTH_FAILED.code)) {
            return false;
        }
        return StrUtil.isNotBlank(video.getVideoUrl());
    }

    /** 历史「授权中」卡住记录：不再走授权，纠正为可训练状态。 */
    private void normalizeLegacyAuthorizingStatus(Long videoId) {
        assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getId, videoId)
                .eq(AssetTrainingVideo::getStatus, TrainingVideoEnum.AUTHORIZING.code)
                .set(AssetTrainingVideo::getStatus, TrainingVideoEnum.AUTH_SUCCESS.code));
    }

    private void dispatchTrainingMq(AssetTrainingVideo video) throws Exception {
        LicenseTaskPayload payload = new LicenseTaskPayload();
        payload.setTaskId(String.valueOf(video.getId()));
        payload.setVideoId(video.getId());
        payload.setNeedNotify(false);
        payload.setSseId(null);
        mqProducer.send(MqTopicConstants.TRAINING_VIDEO_TASK, JSON.toJSONString(payload));
    }
}
