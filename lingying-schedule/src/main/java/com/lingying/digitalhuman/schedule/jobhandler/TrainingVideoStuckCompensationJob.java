package com.lingying.digitalhuman.schedule.jobhandler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.enums.TrainingVideoEnum;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.schedule.consumer.training.TrainingVideoStuckResumeHelper;
import com.lingying.digitalhuman.schedule.support.FastVideoV2TraceHelper;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 训练视频长时间 trainingStatus=0（未训练）补偿：重投 {@code TRAINING_VIDEO_TASK}（不做授权）。
 * <p>集群安全：按视频 ID 分布式锁 + Redis 防抖与次数上限（见 {@link TrainingVideoStuckResumeHelper}）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrainingVideoStuckCompensationJob {

    private final IAssetTrainingVideoService assetTrainingVideoService;
    private final DigitalHumanRoutingProperties digitalHumanRoutingProperties;
    private final TrainingVideoStuckResumeHelper resumeHelper;
    private final RedissonClient redissonClient;

    @Scheduled(fixedDelay = 120_000, initialDelay = 90_000)
    public void compensateStuckTrainingVideos() {
        int stuckMinutes = digitalHumanRoutingProperties.getTrainingVideoStuckMinutes();
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(Math.max(1, stuckMinutes));
        log.debug(">>>> 训练视频补偿扫描开始，stuckMinutes={}, 阈值时间={}", stuckMinutes, threshold);
        List<AssetTrainingVideo> stuckList = assetTrainingVideoService.list(new LambdaQueryWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getTrainingStatus, 0)
                .ne(AssetTrainingVideo::getStatus, TrainingVideoEnum.AUTH_FAILED.code)
                .isNotNull(AssetTrainingVideo::getVideoUrl)
                .ne(AssetTrainingVideo::getVideoUrl, "")
                .lt(AssetTrainingVideo::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            log.debug(">>>> 训练视频补偿扫描：无超时记录");
            return;
        }
        log.info(">>>> 训练视频未训练补偿：发现 {} 条超时记录（阈值 {} 分钟）", stuckList.size(), stuckMinutes);
        for (AssetTrainingVideo video : stuckList) {
            compensateOne(video);
        }
    }

    private void compensateOne(AssetTrainingVideo video) {
        log.debug(">>>> 训练视频 {} 补偿开始处理", video.getId());
        String lockKey = LockKeyConstants.TRAINING_VIDEO_COMPENSATE.formatted(video.getId());
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 训练视频 {} 补偿：获取锁失败，跳过本轮", video.getId());
                return;
            }
            FastVideoV2TraceHelper.applyTrainingTrace(redissonClient, video.getId());
            AssetTrainingVideo fresh = assetTrainingVideoService.queryByIdAny(video.getId());
            if (!TrainingVideoStuckResumeHelper.isEligibleForCompensate(fresh)) {
                log.debug(">>>> 训练视频 {} 补偿：重新查询后不满足补偿条件 trainingStatus={} status={} videoUrl={}，跳过",
                        video.getId(),
                        fresh != null ? fresh.getTrainingStatus() : "null",
                        fresh != null ? fresh.getStatus() : "null",
                        fresh != null ? fresh.getVideoUrl() : "null");
                return;
            }
            log.info(">>>> 训练视频 {} 补偿：状态校验通过，准备投递 MQ", video.getId());
            // 状态校验通过，提前释放锁再投递 MQ，避免 Consumer 锁竞争
            lock.unlock();
            acquired = false;
            boolean result = resumeHelper.tryCompensate(fresh);
            log.info(">>>> 训练视频 {} 补偿：tryCompensate 结果={}", video.getId(), result);
        } catch (Exception e) {
            log.error(">>>> 训练视频 {} 未训练补偿失败", video.getId(), e);
        } finally {
            BizTraceContext.clear();
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
