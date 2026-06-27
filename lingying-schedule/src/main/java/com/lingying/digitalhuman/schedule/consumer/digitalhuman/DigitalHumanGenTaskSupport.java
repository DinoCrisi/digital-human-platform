package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TrainModelCommand;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanGenNotifyMsg;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;

/**
 * 文生/图生数字人异步任务共用：Duix 训练、失败落库、SSE 广播。
 */
@Slf4j
@Component
public class DigitalHumanGenTaskSupport {

    /** MQ 系统异常最大重试次数（不含首次执行） */
    public static final int MAX_MQ_SYSTEM_RETRIES = 3;

    private static final String MQ_RETRY_KEY_PREFIX = "lingying:dh:mq-retry:";

    @Resource
    private IAssetDigitalHumanService digitalHumanService;
    @Resource
    private DigitalHumanIntegrationFacade digitalHumanIntegration;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private TaskQueueService taskQueueService;

    /**
     * @return true 表示应直接 ACK、不再执行业务（不存在 / 已成功 / 已失败）
     */
    public boolean shouldSkipAndAck(AssetDigitalHumanVo digitalHuman, Long digitalHumanId) {
        if (digitalHuman == null) {
            log.warn(">>>> 数字人 {} 不存在，跳过并 ACK", digitalHumanId);
            return true;
        }
        if (ObjUtil.equals(digitalHuman.getStatus(), 1)) {
            log.warn(">>>> 数字人 {} 已完成，跳过并 ACK", digitalHumanId);
            clearMqRetryCounter(digitalHumanId);
            return true;
        }
        if (ObjUtil.equals(digitalHuman.getStatus(), 2)) {
            log.warn(">>>> 数字人 {} 已失败，跳过并 ACK，避免重复消费", digitalHumanId);
            return true;
        }
        return false;
    }

    /**
     * 记录一次可重试的系统异常；达到上限后返回 true（应 ACK 并标记失败）。
     */
    public boolean recordSystemFailureAndShouldGiveUp(Long digitalHumanId) {
        RAtomicLong counter = redissonClient.getAtomicLong(MQ_RETRY_KEY_PREFIX + digitalHumanId);
        long attempts = counter.incrementAndGet();
        counter.expire(Duration.ofDays(2));
        log.warn(">>>> 数字人 {} MQ 系统异常重试计数 {}/{}", digitalHumanId, attempts, MAX_MQ_SYSTEM_RETRIES);
        return attempts >= MAX_MQ_SYSTEM_RETRIES;
    }

    public void clearMqRetryCounter(Long digitalHumanId) {
        redissonClient.getAtomicLong(MQ_RETRY_KEY_PREFIX + digitalHumanId).delete();
    }

    public boolean finalizeFailure(String taskId, String sseId, Long digitalHumanId, String errMsg) {
        FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(errMsg, FailReasonDomain.DIGITAL_HUMAN);
        boolean ack = handleFailure(digitalHumanId, failPayload);
        broadcastResult(taskId, sseId, digitalHumanId, 2, failPayload.getUserReason(), null);
        clearMqRetryCounter(digitalHumanId);
        return ack;
    }

    public void trainDuixModel(String dhProviderCode, Long digitalHumanId, String name, String trainingVideoUrl)
            throws IOException {
        AssetDigitalHuman existing = digitalHumanService.getById(digitalHumanId);
        if (DigitalHumanGenPipeline.isGenerationComplete(existing)) {
            log.info(">>>> 数字人 {} 已有 thirdpartyId={}，跳过重复训练",
                    digitalHumanId, existing.getThirdpartyId());
            return;
        }

        log.info(">>>> 数字人 {} 开始训练, provider={}, videoUrl={}", digitalHumanId, dhProviderCode, trainingVideoUrl);

        TrainModelCommand command = TrainModelCommand.builder()
                .videoUrl(trainingVideoUrl)
                .modelName(StrUtil.isNotBlank(name) ? name : "数字人_" + digitalHumanId)
                .build();

        var response = digitalHumanIntegration.trainModel(dhProviderCode, command);
        var data = response.requireData("数字人训练失败");
        String modelId = data.getModelId();
        boolean updateRes = digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .eq(AssetDigitalHuman::getStatus, 0)
                .set(AssetDigitalHuman::getThirdpartyId, modelId)
                .set(AssetDigitalHuman::getStatus, 1)
                .set(AssetDigitalHuman::getIsPublic, 0));

        if (!updateRes) {
            AssetDigitalHuman fresh = digitalHumanService.getById(digitalHumanId);
            if (DigitalHumanGenPipeline.isGenerationComplete(fresh)) {
                log.info(">>>> 数字人 {} 并发训练已完成, modelId={}", digitalHumanId, fresh.getThirdpartyId());
                return;
            }
            throw BusinessException.error("数字人训练成功但数据库状态更新失败");
        }

        log.info(">>>> 数字人 {} Duix 训练成功, modelId={}", digitalHumanId, modelId);
    }

    /**
     * 并发冲突类错误：另一流程可能已成功或仍在进行，不宜立即 markFailed。
     */
    public static boolean isLikelyConcurrentConflict(String message) {
        if (StrUtil.isBlank(message)) {
            return false;
        }
        return message.contains("更新训练视频地址失败")
                || message.contains("数字人训练成功但数据库状态更新失败")
                || message.contains("数字人已标记失败，无法更新训练视频地址");
    }

    public boolean handleFailure(Long digitalHumanId, FailReasonPayload failPayload) {
        log.warn(">>>> 数字人 {} 标记失败: userReason={}, detail={}", digitalHumanId,
                failPayload.getUserReason(),
                StrUtil.subPre(failPayload.getSystemFailReason(), 500));
        try {
            digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                    .eq(AssetDigitalHuman::getId, digitalHumanId)
                    .eq(AssetDigitalHuman::getStatus, 0)
                    .set(AssetDigitalHuman::getStatus, 2)
                    .set(AssetDigitalHuman::getErrorMsg, FailReasonCodec.toJson(
                            failPayload.getUserReason(), failPayload.getSystemFailReason())));
            settleTaskQueueByDhId(digitalHumanId, false);
            return true;
        } catch (Exception dbEx) {
            log.error(">>>> 数字人 {} 更新失败状态异常，保留 MQ", digitalHumanId, dbEx);
            return false;
        }
    }

    public boolean handleFailure(Long digitalHumanId, String errMsg) {
        return handleFailure(digitalHumanId,
                FailReasonTranslator.translateSystemReason(errMsg, FailReasonDomain.DIGITAL_HUMAN));
    }

    public void broadcastResult(String taskId, String sseId, Long digitalHumanId, Integer status,
                                String reason, String trainingVideoUrl) {
        if (status != null && status == 1) {
            settleTaskQueueByDhId(digitalHumanId, true);
        }
        Long userId = resolveOwnerUserId(digitalHumanId);
        if (!SseNotifyTargets.canPush(userId, sseId)) {
            return;
        }
        try {
            DigitalHumanGenNotifyMsg msg = new DigitalHumanGenNotifyMsg();
            msg.setTaskId(taskId);
            msg.setUserId(userId);
            msg.setSseId(sseId);
            msg.setDigitalHumanId(digitalHumanId);
            msg.setStatus(status);
            msg.setReason(reason);
            msg.setTrainingVideoUrl(trainingVideoUrl);
            redissonClient.getTopic(MqTopicConstants.VIDEO_GEN_DH_RESULT).publish(JSON.toJSONString(msg));
            if (status != null && status == 2) {
                log.warn(">>>> 数字人 {} 已广播生成失败 status={}, reason={}",
                        digitalHumanId, status, cn.hutool.core.util.StrUtil.subPre(reason, 200));
            } else {
                log.info(">>>> 数字人 {} 已广播生成结果 status={}", digitalHumanId, status);
            }
        } catch (Exception e) {
            log.error(">>>> 数字人 {} 广播结果失败", digitalHumanId, e);
        }
    }

    private Long resolveOwnerUserId(Long digitalHumanId) {
        if (digitalHumanId == null) {
            return null;
        }
        AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
        return dh != null ? dh.getUserId() : null;
    }

    private void settleTaskQueueByDhId(Long digitalHumanId, boolean success) {
        if (digitalHumanId == null) {
            return;
        }
        try {
            AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
            if (dh == null || dh.getGenType() == null) {
                return;
            }
            String taskType = resolveDhTaskType(dh.getGenType());
            if (taskType != null) {
                taskQueueService.settle(taskType, digitalHumanId, success);
            }
        } catch (Exception e) {
            log.warn(">>>> task_queue settle DH error digitalHumanId={}", digitalHumanId, e);
        }
    }

    private static String resolveDhTaskType(Integer genType) {
        if (genType == null) return null;
        return switch (genType) {
            case 1 -> TaskQueueTypes.VIDEO_GEN_DH;
            case 2 -> TaskQueueTypes.IMG_GEN_DH;
            case 3 -> TaskQueueTypes.TEXT_GEN_DH;
            default -> null;
        };
    }
}
