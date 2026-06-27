package com.lingying.digitalhuman.schedule.consumer.training;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import cn.hutool.core.util.ObjUtil;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
// 注意：原 LicenseTaskPayload 建议重命名为 TrainingTaskPayload
import com.lingying.digitalhuman.core.mq.msg.LicenseTaskPayload;
// 注意：原 VideoAuditNotifyMsg 建议重命名为 VideoTrainingNotifyMsg
import com.lingying.digitalhuman.core.mq.msg.VideoAuditNotifyMsg;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TrainModelCommand;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2TrainingDonePayload;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.lingying.digitalhuman.schedule.support.FastVideoV2TraceHelper;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class TrainingVideoTaskConsumersTmp {

    /** 与 {@link com.lingying.digitalhuman.schedule.jobhandler.TrainingVideoStuckCompensationJob} 共用 */
    private static final int LOCK_LEASE_MINUTES = 5;

    @Resource
    Executor mqConsumerExecutor;
    @Resource
    IAssetTrainingVideoService assetTrainingVideoService;
    @Resource
    RedissonClient redissonClient;
    @Resource
    DigitalHumanIntegrationFacade digitalHumanIntegration;
    @Resource
    TrainingVideoTrainResultHandler trainingVideoTrainResultHandler;
    @Resource
    MqProducer mqProducer;
    @Resource
    IVideoProjectService videoProjectService;

    @Value("${lingying.callback-url}")
    private String callbackUrl;

    /**
     * 消费者：处理视频训练任务
     */
    @MqListener(topic = MqTopicConstants.TRAINING_VIDEO_TASK, group = "training-video", batchSize = 10)
    public void handleTrainingTask(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) return;

        log.info(">>>> 收到视频训练任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) continue;

            LicenseTaskPayload payload = JSON.parseObject(message.getPayload(), LicenseTaskPayload.class);

            // 提交到线程池异步处理单个任务
            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleVideoTask(payload);

                    if (shouldAck) {
                        MqAck individualAck = (MqAck) message.getHeaders().get("ACK");
                        if (individualAck != null) {
                            individualAck.acknowledge();
                            log.info(">>>> 视频训练任务 {} 消费结束，已手动 ACK", payload.getVideoId());
                        }
                    } else {
                        log.warn(">>>> 视频训练任务 {} 处理未通过，拒绝 ACK，等待 MQ 重新投递", payload.getVideoId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 处理队列消息发生未知严重异常，拒绝 ACK", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            log.info(">>>> 本批次 {} 条视频训练任务完成调度", messages.size());
        } catch (Exception e) {
            log.error("等待批处理任务完成时发生异常", e);
        }
    }

    /**
     * 核心编排：处理单个视频的训练投递流程
     * @return true 代表可以 ACK，false 代表需重试
     */
    private boolean processSingleVideoTask(LicenseTaskPayload payload) {
        Long videoId = payload.getVideoId();
        if (videoId == null) {
            return true;
        }
        String lockKey = LockKeyConstants.TRAINING_VIDEO_COMPENSATE.formatted(videoId);
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, LOCK_LEASE_MINUTES, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 训练视频 {} 正在被其他流程处理（补偿Job），直接ACK由补偿Job处理", videoId);
                return true;
            }
            return doProcessSingleVideoTask(payload);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn(">>>> 训练视频 {} 获取分布式锁被中断", videoId);
            return true;
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private boolean doProcessSingleVideoTask(LicenseTaskPayload payload) {
        Long videoId = payload.getVideoId();
        String taskId = payload.getTaskId();
        String sseId = payload.getSseId();
        Boolean needNotify = payload.getNeedNotify();
        // 短时轮询 Redis pending key，给 Register 消费者一个写入窗口（最多 ~900ms）
        pollFastVideoV2Pending(videoId);
        Long linkedProjectId = FastVideoV2TraceHelper.resolveProjectId(redissonClient, videoId);
        FastVideoV2TraceHelper.applyTrainingTrace(redissonClient, videoId);

        try {
            // 1. 获取视频信息
            AssetTrainingVideo video = assetTrainingVideoService.queryById(videoId);
            if (video == null) {
                log.warn(">>>> 训练视频 {} 不存在，跳过处理并 ACK", videoId);
                return true;
            }
            if (ObjUtil.equals(video.getTrainingStatus(), 1)) {
                // fast-v2 重试场景：引入短时间轮询，避免与 Register 消息发生极短时间的时序竞态
                String pendingKey = MqTopicConstants.redisFastVideoV2PendingKey(videoId);

                boolean hasPendingContext = false;
                // 最大轮询 4 次，每次间隔 500ms（总计最多等 2 秒）
                for (int i = 0; i < 4; i++) {
                    if (redissonClient.getBucket(pendingKey).isExists()) {
                        hasPendingContext = true;
                        break;
                    }
                    try {
                        Thread.sleep(500); // 暂歇 500ms 等待另一个消费者写完 Redis
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }

                if (hasPendingContext) {
                    log.info(">>>> 训练视频已训练完成且存在 fast-v2 待恢复上下文，补发训练结束 MQ videoId={}", videoId);
                    notifyFastVideoV2TrainingDone(videoId, true, null);
                    return true;
                }
                if (isFastV2TmpTrainingVideo(video)) {
                    // fast-v2 临时素材：pending 可能尚未写入，继续 NACK 等待竞态窗口
                    log.warn(">>>> 训练视频 {} 已训练完成(isTmp)，等待2秒仍无 fast-v2 pending，拒绝ACK等待重试", videoId);
                    return false;
                }
                log.info(">>>> 训练视频 {} 已训练完成（素材库），重复消息直接 ACK", videoId);
                return true;
            }

            String provider = video.getDhProviderCode();
            String modelName = StrUtil.isNotBlank(video.getName()) ? video.getName() : "数字人_" + videoId;
            String maskedVideoUrl = ScheduleLogUtils.maskUrl(video.getVideoUrl(), 200);
            log.info(">>>> 训练视频开始调用训练接口 {}, taskId={}, provider={}, modelName={}, videoUrl={}",
                    BizTraceContext.formatIds(linkedProjectId, videoId), taskId, provider,
                    ScheduleLogUtils.truncate(modelName, 100), maskedVideoUrl);

            TrainModelCommand command = TrainModelCommand.builder()
                    .videoUrl(video.getVideoUrl())
                    .modelName(modelName)
                    .build();

            long startMs = System.currentTimeMillis();
            var response = digitalHumanIntegration.trainModel(video.getDhProviderCode(), command);
            long costMs = System.currentTimeMillis() - startMs;

            if (response == null) {
                log.warn(">>>> 训练接口返回为空 videoId={}, taskId={}, provider={}, costMs={}",
                        videoId, taskId, provider, costMs);
            } else {
                String respMsg = ScheduleLogUtils.truncate(response.getMessage(), 200);
                String modelId = (response.getData() != null) ? response.getData().getModelId() : null;
                String audioUrl = (response.getData() != null) ? response.getData().getReferenceAudioUrl() : null;
                log.info(">>>> 训练接口返回 videoId={}, taskId={}, provider={}, success={}, costMs={}, msg={}, modelId={}, audioUrl={}",
                        videoId, taskId, provider, response.isSuccess(), costMs, respMsg,
                        ScheduleLogUtils.truncate(modelId, 120),
                        ScheduleLogUtils.maskUrl(audioUrl, 200));
            }

            if (response != null && response.isSuccess() && response.getData() != null) {
                var data = response.getData();
                log.info(">>>> 训练视频 {} 数字人训练成功, modelId={}, audioUrl={}",
                        videoId, data.getModelId(), data.getReferenceAudioUrl());

                boolean updateRes = trainingVideoTrainResultHandler.persistTrainSuccess(video, data);

                if (updateRes) {
                    videoProjectService.updateAudioUrl(video.getId(), data.getReferenceAudioUrl());
                    notifyFastVideoV2TrainingDone(videoId, true, null);
                } else {
                    notifyFastVideoV2TrainingDone(videoId, false, "训练结果落库失败");
                }

                if (updateRes && Boolean.TRUE.equals(needNotify) && StrUtil.isNotBlank(taskId)) {
                    broadcastTrainingResult(taskId, videoId, sseId, 1, "视频训练成功");
                }
                return true;
            } else {
                String errMsg = response != null ? response.getMessage() : "SDK返回为空";
                throw BusinessException.error(errMsg);
            }

        } catch (BusinessException | DataIntegrityViolationException be) {
            // 业务异常，落库失败并ACK
            log.error(">>>> 训练视频训练业务失败 {}, taskId={}, msg={}",
                    BizTraceContext.formatIds(linkedProjectId, videoId), taskId,
                    ScheduleLogUtils.truncate(be.getMessage(), 200));
            return handleFailure(videoId, taskId, sseId, needNotify, be.getMessage());

        } catch (Exception e) {
            // 系统异常，拒绝 ACK 等待重试
            log.error(">>>> 训练视频训练发生系统异常 {}, taskId={}, msg={}",
                    BizTraceContext.formatIds(linkedProjectId, videoId), taskId,
                    ScheduleLogUtils.safeMessage(e, 200), e);
            return handleFailure(videoId, taskId, sseId, needNotify, e.getMessage());
        } finally {
            BizTraceContext.clear();
        }
    }

    /**
     * 短时轮询 Redis pending key，应对 Register 消费者与训练消费者之间的时序竞态。
     * 轮询最多 3 次 × 300ms = ~900ms，使 resolveProjectId 有机会从稍晚到达的 Register 消息中读到 projectId。
     */
    private void pollFastVideoV2Pending(Long videoId) {
        String pendingKey = MqTopicConstants.redisFastVideoV2PendingKey(videoId);
        for (int i = 0; i < 3; i++) {
            try {
                if (redissonClient.getBucket(pendingKey).isExists()) {
                    return;
                }
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /**
     * 处理失败逻辑并落库
     */
    private boolean handleFailure(Long videoId, String taskId, String sseId, Boolean needNotify, String errMsg) {
        FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                errMsg, FailReasonDomain.TRAINING_VIDEO);
        log.warn(">>>> 训练视频 {} 训练失败: userReason={}, detail={}", videoId,
                failPayload.getUserReason(),
                StrUtil.subPre(failPayload.getSystemFailReason(), 500));
        notifyFastVideoV2TrainingDone(videoId, false, failPayload.getSystemFailReason());
        try {
            assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                    .set(AssetTrainingVideo::getTrainingStatus, 2)
                    .set(AssetTrainingVideo::getErrorMsg, FailReasonCodec.toJson(
                            failPayload.getUserReason(),
                            failPayload.getSystemFailReason()))
                    .eq(AssetTrainingVideo::getId, videoId)
            );

            // 训练失败通知前端
            if (StrUtil.isNotBlank(taskId)) {
                broadcastTrainingResult(taskId, videoId, sseId, 2,
                        "视频训练失败：" + failPayload.getUserReason(),
                        failPayload.getSystemFailReason());
            }
            return true;
        } catch (Exception dbEx) {
            log.error(">>>> 连数据库兜底更新失败状态都发生了异常，必须保留 MQ 消息！", dbEx);
            return false;
        }
    }

    /** fast-v2 流程使用 isTmp=1 的临时训练视频，需与 pending 注册竞态配合。 */
    private static boolean isFastV2TmpTrainingVideo(AssetTrainingVideo video) {
        return video != null && ObjUtil.equals(video.getIsTmp(), 1);
    }

    /**
     * 快速创作 v2：通过统一 MQ 通知训练结束，由 {@link com.lingying.digitalhuman.schedule.consumer.video.FastVideoV2TrainingDoneConsumer} 续跑。
     */
    private void notifyFastVideoV2TrainingDone(Long trainingVideoId, boolean success, String reason) {
        FastVideoV2TrainingDonePayload payload = new FastVideoV2TrainingDonePayload();
        payload.setTrainingVideoId(trainingVideoId);
        payload.setSuccess(success);
        payload.setReason(reason);
        try {
            mqProducer.send(MqTopicConstants.FAST_VIDEO_V2_TRAINING_DONE_TASK, JSON.toJSONString(payload));
            log.info(">>>> FastVideoV2 已投递训练结束 MQ videoId={}, success={}", trainingVideoId, success);
        } catch (Exception e) {
            log.error(">>>> FastVideoV2 训练结束 MQ 投递失败 videoId={}", trainingVideoId, e);
        }
    }

    /**
     * 广播结果通知Web端 (含成功和失败)
     */
    private void broadcastTrainingResult(String taskId, Long videoId, String sseId, Integer status, String reason) {
        broadcastTrainingResult(taskId, videoId, sseId, status, reason, null);
    }

    private void broadcastTrainingResult(String taskId, Long videoId, String sseId, Integer status, String reason, String reasonDetail) {
        try {
            VideoAuditNotifyMsg msg = new VideoAuditNotifyMsg();
            msg.setTaskId(taskId);
            msg.setVideoId(String.valueOf(videoId));
            msg.setTrainingStatus(status);
            msg.setReason(reason);
            msg.setReasonDetail(reasonDetail);
            msg.setSseId(sseId);

            redissonClient.getTopic(MqTopicConstants.TRAINING_VIDEO_RESULT).publish(JSON.toJSONString(msg));
            log.info(">>>> 视频 {} 广播训练结果成功, 当前状态: {}", videoId, status);
        } catch (Exception e) {
            log.error(">>>> 视频 {} 广播训练结果失败", videoId, e);
        }
    }
}