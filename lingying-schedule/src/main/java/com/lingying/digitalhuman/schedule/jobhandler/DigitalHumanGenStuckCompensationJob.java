package com.lingying.digitalhuman.schedule.jobhandler;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.common.constants.DigitalHumanGenTypeConstants;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanImgGenPayload;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanTextGenPayload;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;
import com.lingying.digitalhuman.schedule.consumer.digitalhuman.DigitalHumanGenPipeline;
import com.lingying.digitalhuman.schedule.consumer.digitalhuman.DigitalHumanGenTaskSupport;
import com.lingying.digitalhuman.schedule.consumer.digitalhuman.VideoGenDhTrainHelper;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 文生/图生/视频生数字人：长时间处于生成中的补偿。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DigitalHumanGenStuckCompensationJob {

    private final IAssetDigitalHumanService digitalHumanService;
    private final DigitalHumanGenPipeline digitalHumanGenPipeline;
    private final VideoGenDhTrainHelper videoGenDhTrainHelper;
    private final DigitalHumanGenTaskSupport genTaskSupport;
    private final DoubaoProperties doubaoProperties;
    private final DigitalHumanRoutingProperties digitalHumanRoutingProperties;
    private final RedissonClient redissonClient;
    @Resource
    private MqProducer mqProducer;
    private static final String CONFLICT_BACKOFF_KEY_PREFIX = "lingying:dh:compensate-conflict-backoff:";

    @Scheduled(fixedDelay = 120_000, initialDelay = 90_000)
    public void compensateStuckDigitalHumans() {
        log.debug(">>>> 数字人生成补偿扫描开始");
        compensateVolcPollStuck();        // 异步轮询补偿：阈值 5 分钟
        compensateVolcPath();             // 原有 20 分钟兜底
        compensateDuixOnlyPath();
        log.debug(">>>> 数字人生成补偿扫描结束");
    }

    private void compensateVolcPath() {
        compensateTextOrImgAtVolcStage();
        compensateTextOrImgAtDuixStage();
    }

    /** 文生/图生：仍在火山阶段（无 trainingVideoUrl） */
    private void compensateTextOrImgAtVolcStage() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(doubaoProperties.resolvedDhGenVolcStuckMinutes());
        List<AssetDigitalHuman> stuckList = digitalHumanService.list(new LambdaQueryWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getStatus, 0)
                .in(AssetDigitalHuman::getGenType,
                        Arrays.asList(DigitalHumanGenTypeConstants.IMAGE_GEN, DigitalHumanGenTypeConstants.TEXT_GEN))
                .and(w -> w.isNull(AssetDigitalHuman::getThirdpartyId)
                        .or()
                        .eq(AssetDigitalHuman::getThirdpartyId, ""))
                .and(w -> w.isNull(AssetDigitalHuman::getTrainingVideoUrl)
                        .or()
                        .eq(AssetDigitalHuman::getTrainingVideoUrl, ""))
                .lt(AssetDigitalHuman::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 数字人火山阶段补偿：发现 {} 条文生/图生卡住记录", stuckList.size());
        for (AssetDigitalHuman dh : stuckList) {
            compensateOneTextOrImg(dh);
        }
    }

    /** 文生/图生：火山已完成，卡在 Duix 训练（有 trainingVideoUrl） */
    private void compensateTextOrImgAtDuixStage() {
        LocalDateTime threshold = LocalDateTime.now()
                .minusMinutes(digitalHumanRoutingProperties.getDhGenDuixStuckMinutes());
        List<AssetDigitalHuman> stuckList = digitalHumanService.list(new LambdaQueryWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getStatus, 0)
                .in(AssetDigitalHuman::getGenType,
                        Arrays.asList(DigitalHumanGenTypeConstants.IMAGE_GEN, DigitalHumanGenTypeConstants.TEXT_GEN))
                .isNotNull(AssetDigitalHuman::getTrainingVideoUrl)
                .ne(AssetDigitalHuman::getTrainingVideoUrl, "")
                .and(w -> w.isNull(AssetDigitalHuman::getThirdpartyId)
                        .or()
                        .eq(AssetDigitalHuman::getThirdpartyId, ""))
                .lt(AssetDigitalHuman::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 数字人 Duix 阶段补偿：发现 {} 条文生/图生卡住记录", stuckList.size());
        for (AssetDigitalHuman dh : stuckList) {
            compensateOneTextOrImg(dh);
        }
    }

    private void compensateDuixOnlyPath() {
        LocalDateTime threshold = LocalDateTime.now()
                .minusMinutes(digitalHumanRoutingProperties.getDhGenDuixStuckMinutes());
        List<AssetDigitalHuman> stuckList = digitalHumanService.list(new LambdaQueryWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getStatus, 0)
                .eq(AssetDigitalHuman::getGenType, DigitalHumanGenTypeConstants.VIDEO_GEN)
                .isNotNull(AssetDigitalHuman::getTrainingVideoUrl)
                .ne(AssetDigitalHuman::getTrainingVideoUrl, "")
                .and(w -> w.isNull(AssetDigitalHuman::getThirdpartyId)
                        .or()
                        .eq(AssetDigitalHuman::getThirdpartyId, ""))
                .lt(AssetDigitalHuman::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 数字人 Duix 训练补偿：发现 {} 条视频生卡住记录", stuckList.size());
        for (AssetDigitalHuman dh : stuckList) {
            compensateOneVideoGen(dh);
        }
    }

    /** 文生/图生：异步轮询崩溃补偿（有 thirdparty_video_task_code 但无 trainingVideoUrl）。阈值 5 分钟。 */
    private static final int VOLC_POLL_STUCK_MINUTES = 5;

    private void compensateVolcPollStuck() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(VOLC_POLL_STUCK_MINUTES);
        List<AssetDigitalHuman> stuckList = digitalHumanService.list(new LambdaQueryWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getStatus, 0)
                .in(AssetDigitalHuman::getGenType,
                        Arrays.asList(DigitalHumanGenTypeConstants.IMAGE_GEN, DigitalHumanGenTypeConstants.TEXT_GEN))
                .isNotNull(AssetDigitalHuman::getThirdpartyVideoTaskCode)
                .and(w -> w.isNull(AssetDigitalHuman::getTrainingVideoUrl)
                        .or()
                        .eq(AssetDigitalHuman::getTrainingVideoUrl, ""))
                .and(w -> w.isNull(AssetDigitalHuman::getThirdpartyId)
                        .or()
                        .eq(AssetDigitalHuman::getThirdpartyId, ""))
                .lt(AssetDigitalHuman::getUpdatedAt, threshold)
                .last("LIMIT 20"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 数字人火山轮询补偿：发现 {} 条轮询超时记录", stuckList.size());
        for (AssetDigitalHuman dh : stuckList) {
            compensateVolcPollOne(dh);
        }
    }

    /**
     * 异步轮询补偿：发 MQ 消息到对应 topic（避免补偿线程被同步 poll 阻塞）。
     * Consumer 收到 MQ 后会走异步轮询路径。
     */
    private void compensateVolcPollOne(AssetDigitalHuman dh) {
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dh.getId());
        RLock lock = redissonClient.getLock(lockKey);
        try {
            boolean acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 数字人 {} 火山轮询补偿：获取锁失败，跳过", dh.getId());
                return; // 异步轮询仍在运行
            }
            // 获取锁后二次校验
            AssetDigitalHuman fresh = digitalHumanService.getById(dh.getId());
            if (fresh == null || fresh.getStatus() != 0) {
                log.debug(">>>> 数字人 {} 火山轮询补偿：状态已变 status={}，跳过", dh.getId(), fresh != null ? fresh.getStatus() : "null");
                return;
            }
            if (StrUtil.isNotBlank(fresh.getThirdpartyId())) {
                log.debug(">>>> 数字人 {} 火山轮询补偿：已有 thirdpartyId={}，跳过", dh.getId(), fresh.getThirdpartyId());
                return;
            }
            if (StrUtil.isNotBlank(fresh.getTrainingVideoUrl())) {
                log.debug(">>>> 数字人 {} 火山轮询补偿：已有 trainingVideoUrl={}，跳过", dh.getId(), fresh.getTrainingVideoUrl());
                return;
            }
            if (StrUtil.isBlank(fresh.getThirdpartyVideoTaskCode())) {
                log.debug(">>>> 数字人 {} 火山轮询补偿：无 thirdpartyVideoTaskCode，跳过", dh.getId());
                return;
            }

            // 状态校验通过，提前释放锁再投递 MQ，避免 Consumer 锁竞争
            lock.unlock();

            log.info(">>>> 数字人 {} 火山轮询补偿：状态校验通过，准备重发 MQ (genType={})", dh.getId(), fresh.getGenType());
            String topic;
            String payload;
            if (DigitalHumanGenTypeConstants.IMAGE_GEN.equals(fresh.getGenType())) {
                topic = MqTopicConstants.IMG_GEN_DH_TASK;
                DigitalHumanImgGenPayload p = new DigitalHumanImgGenPayload();
                p.setDigitalHumanId(fresh.getId());
                p.setUserId(fresh.getUserId());
                p.setTaskId(String.valueOf(fresh.getId()));
                payload = JSON.toJSONString(p);
            } else {
                topic = MqTopicConstants.TEXT_GEN_DH_TASK;
                DigitalHumanTextGenPayload p = new DigitalHumanTextGenPayload();
                p.setDigitalHumanId(fresh.getId());
                p.setUserId(fresh.getUserId());
                p.setTaskId(String.valueOf(fresh.getId()));
                payload = JSON.toJSONString(p);
            }
            mqProducer.send(topic, payload);
            log.info(">>>> 数字人 {} 异步轮询补偿 MQ 已投递到 {}", fresh.getId(), topic);
        } catch (Exception e) {
            log.error(">>>> 数字人 {} 火山轮询补偿异常", dh.getId(), e);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void compensateOneTextOrImg(AssetDigitalHuman dh) {
        log.debug(">>>> 数字人 {} 文生/图生补偿开始处理", dh.getId());
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dh.getId());
        String conflictBackoffKey = conflictBackoffKey(dh.getId());
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            if (redissonClient.getBucket(conflictBackoffKey).isExists()) {
                log.debug(">>>> 数字人 {} 补偿冲突冷却中，跳过本轮", dh.getId());
                return;
            }
            acquired = lock.tryLock(0, 30, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 数字人 {} 文生/图生补偿：获取锁失败，跳过", dh.getId());
                return;
            }
            BizTraceContext.setDigitalHuman(dh.getId(), BizStep.COMPENSATE);
            AssetDigitalHuman fresh = digitalHumanService.getById(dh.getId());
            if (fresh == null || fresh.getStatus() == null || fresh.getStatus() != 0) {
                log.debug(">>>> 数字人 {} 文生/图生补偿：状态已变 status={}，跳过", dh.getId(), fresh != null ? fresh.getStatus() : "null");
                return;
            }
            if (StrUtil.isNotBlank(fresh.getThirdpartyId())) {
                log.debug(">>>> 数字人 {} 文生/图生补偿：已有 thirdpartyId={}，跳过", dh.getId(), fresh.getThirdpartyId());
                return;
            }
            String taskId = String.valueOf(fresh.getId());
            Long userId = fresh.getUserId();
            log.info(">>>> 数字人 {} 补偿：resume stage={}", fresh.getId(),
                    digitalHumanGenPipeline.resolveResumeStage(fresh));
            digitalHumanGenPipeline.resumeFromCurrentState(fresh, userId, taskId, null);
            genTaskSupport.clearMqRetryCounter(fresh.getId());
        } catch (BusinessException e) {
            if (DigitalHumanGenTaskSupport.isLikelyConcurrentConflict(e.getMessage())) {
                redissonClient.getBucket(conflictBackoffKey).set("1", 5, TimeUnit.MINUTES);
                log.warn(">>>> 数字人 {} 补偿遇到并发冲突，进入冷却不标记失败: {}", dh.getId(), e.getMessage());
                return;
            }
            log.error(">>>> 数字人 {} 文生/图生补偿业务失败: {}", dh.getId(), e.getMessage());
            markFailed(dh.getId(), e.getMessage());
        } catch (Exception e) {
            log.error(">>>> 数字人 {} 文生/图生补偿系统异常", dh.getId(), e);
            if (genTaskSupport.recordSystemFailureAndShouldGiveUp(dh.getId())) {
                markFailed(dh.getId(), "系统异常超过最大重试次数: " + e.getMessage());
            }
        } finally {
            BizTraceContext.clear();
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void compensateOneVideoGen(AssetDigitalHuman dh) {
        log.debug(">>>> 数字人 {} 视频生补偿开始处理", dh.getId());
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dh.getId());
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 30, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 数字人 {} 视频生补偿：获取锁失败，跳过", dh.getId());
                return;
            }
            BizTraceContext.setDigitalHuman(dh.getId(), BizStep.COMPENSATE);
            AssetDigitalHuman fresh = digitalHumanService.getById(dh.getId());
            if (fresh == null || fresh.getStatus() == null || fresh.getStatus() != 0) {
                log.debug(">>>> 数字人 {} 视频生补偿：状态已变 status={}，跳过", dh.getId(), fresh != null ? fresh.getStatus() : "null");
                return;
            }
            if (StrUtil.isBlank(fresh.getTrainingVideoUrl()) || StrUtil.isNotBlank(fresh.getThirdpartyId())) {
                log.debug(">>>> 数字人 {} 视频生补偿：条件不满足 trainingVideoUrl={} thirdpartyId={}，跳过",
                        dh.getId(), fresh.getTrainingVideoUrl(), fresh.getThirdpartyId());
                return;
            }
            AssetDigitalHumanVo vo = digitalHumanService.getVoById(fresh.getId(), fresh.getUserId());
            log.info(">>>> 数字人 {} 补偿：视频生 Duix 训练", fresh.getId());
            videoGenDhTrainHelper.trainFromExistingVideo(vo, fresh.getUserId());
            genTaskSupport.clearMqRetryCounter(fresh.getId());
        } catch (BusinessException e) {
            log.error(">>>> 数字人 {} 视频生补偿业务失败: {}", dh.getId(), e.getMessage());
            markFailed(dh.getId(), e.getMessage());
        } catch (Exception e) {
            log.error(">>>> 数字人 {} 视频生补偿系统异常", dh.getId(), e);
            if (genTaskSupport.recordSystemFailureAndShouldGiveUp(dh.getId())) {
                markFailed(dh.getId(), "系统异常超过最大重试次数: " + e.getMessage());
            }
        } finally {
            BizTraceContext.clear();
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void markFailed(Long digitalHumanId, String message) {
        genTaskSupport.handleFailure(digitalHumanId, StrUtil.subPre(
                StrUtil.blankToDefault(message, "补偿任务失败"), 500));
        genTaskSupport.clearMqRetryCounter(digitalHumanId);
    }

    private String conflictBackoffKey(Long digitalHumanId) {
        return CONFLICT_BACKOFF_KEY_PREFIX + digitalHumanId;
    }
}
