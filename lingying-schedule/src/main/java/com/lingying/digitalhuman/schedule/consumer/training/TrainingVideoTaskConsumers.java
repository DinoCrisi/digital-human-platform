package com.lingying.digitalhuman.schedule.consumer.training;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.TrainingVideoEnum;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.LicenseTaskPayload;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.mq.msg.VideoAuditNotifyMsg;
import com.lingying.digitalhuman.integration.aliyun.AliyunAuthService;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TrainModelCommand;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
//@Component
public class TrainingVideoTaskConsumers {

    @Resource
    AliyunAuthService aliyunAuthService;
    @Resource
    Executor mqConsumerExecutor;
    @Resource
    IAssetTrainingVideoService assetTrainingVideoService;
    @Resource
    IVideoProjectService videoProjectService;
    @Resource
    RedissonClient redissonClient;
    @Resource
    DigitalHumanIntegrationFacade digitalHumanIntegration;
    @Resource
    TrainingVideoTrainResultHandler trainingVideoTrainResultHandler;

    @Value("${lingying.callback-url}")
    private String callbackUrl;

    // 固定的授权关键词
    private static final String AUTH_KEYWORD = "本人同意使用本视频及授权视频中的形象和声音，用于生成AI数字人。";

    /**
     * 消费者 处理授权与训练任务
     */
    @MqListener(topic = MqTopicConstants.TRAINING_VIDEO_LICENSE_TASK, group = "training-licence", batchSize = 10)
    public void handleLicenseTask(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) return;

        log.info(">>>> 收到授权并训练审核任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) continue;

            LicenseTaskPayload payload = JSON.parseObject(message.getPayload(), LicenseTaskPayload.class);

            // 提交到线程池异步处理单个任务
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {

                processSingleVideoTask(payload);

                // 如果上方业务正常闭环（或出现可预期失败被吞掉），执行单条 ACK
                // 如果抛出了 RuntimeException(需重试异常)，则会跳过此处，走 below 的 exceptionally
                MqAck individualAck = (MqAck) message.getHeaders().get("ACK");
                if (individualAck != null) {
                    individualAck.acknowledge();
                }

            }, mqConsumerExecutor).exceptionally(throwable -> {
                log.error("重大意外中断流程，跳过单条 ACK，留给死信处理: {}", throwable.getMessage());
                return null;
            });

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            log.info(">>>> 本批次 {} 条授权与训练任务完成调度", messages.size());
        } catch (Exception e) {
            log.error("等待批处理任务完成时发生异常", e);
        }
    }

    /**
     * 核心编排：处理单个视频的审核与训练投递流程
     */
    private void processSingleVideoTask(LicenseTaskPayload payload) {
        Long videoId = payload.getVideoId();
        String taskId = payload.getTaskId();
        String sseId = payload.getSseId();
        try {
            // 1. 状态强校验
            AssetTrainingVideo video = assetTrainingVideoService.queryById(videoId);
            if (video == null || !TrainingVideoEnum.AUTHORIZING.code.equals(video.getStatus())) {
                log.warn(">>>> 视频 {} 状态不为授权中或不存在，跳过处理", videoId);
                return;
            }

            // 2. 执行审核逻辑 (包含并发请求阿里服务: 人脸比对与语音转写校验)
            Result result = executeAuditLogic(video);

            // 3. 更新审核结果落库
            String errorMsgJson = result.getReason();
            if (!result.isSuccess() && StrUtil.isNotBlank(result.getReason())) {
                FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                        result.getReason(), FailReasonDomain.TRAINING_VIDEO);
                errorMsgJson = FailReasonCodec.toJson(failPayload.getUserReason(), failPayload.getSystemFailReason());
            }
            boolean updateRes = assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                    .set(AssetTrainingVideo::getStatus, result.isSuccess() ? TrainingVideoEnum.AUTH_SUCCESS.code : TrainingVideoEnum.AUTH_FAILED.code)
                    .set(AssetTrainingVideo::getErrorMsg, errorMsgJson)
                    .eq(AssetTrainingVideo::getId, videoId)
                    .eq(AssetTrainingVideo::getStatus, TrainingVideoEnum.AUTHORIZING.code)
            );

            if (!updateRes) {
                log.error(">>>> 视频 {} 乐观锁冲突或记录已被删除，数据库更新失败", videoId);
                return;
            }
            log.info(">>>> 视频 {} 授权审核完成，状态更新为: {}", videoId, result.getStatus());

            // 4. 广播审核结果通知前端 (不论成功还是失败，都需要通知 Web 端)
            if (Boolean.TRUE.equals(payload.getNeedNotify()) && StrUtil.isNotBlank(taskId)) {
                broadcastAuditResult(taskId, videoId, sseId, result);
            }

            // 5. 判断审核是否通过。如果失败，流程终止，不进行后续训练提交
            if (!TrainingVideoEnum.AUTH_SUCCESS.code.equals(result.getStatus())) {
                log.warn(">>>> 视频 {} 审核未通过 (原因: {})，流程终止，不提交训练", videoId, result.getReason());
                return;
            }

            // 6. 审核通过，提交给第三方进行数字人训练
            submitForTraining(sseId, video);

        } catch (RuntimeException re) {
            // 【关键点】如果底层爆出第三方服务断联等严重异常，向上抛出，触发外层 exceptionally 阻断 ACK 等待重试
            throw re;
        } catch (Exception e) {
            log.error(">>>> 处理视频 {} 授权训练任务时发生未知异常", videoId, e);
            // 其他未知异常记录日志，兜底闭环，正常 ACK 避免消息无限卡死
        }
    }

    /**
     * 步骤 A: 独立出的审核逻辑 (校验人脸、语音文案等)
     */
    private Result executeAuditLogic(AssetTrainingVideo video) {
        log.info(">>>> 视频 {} 开始进行实人认证及语音校验审核...", video.getId());

        String videoUrl = video.getVideoUrl();
        String licensedVideoUrl = video.getLicensedVideoUrl();

        try {
            // 并发发起阿里服务调用
            CompletableFuture<Boolean> faceMatchFuture = aliyunAuthService.verifyFaceMatch(videoUrl, licensedVideoUrl);
            CompletableFuture<String> asrTextFuture = aliyunAuthService.extractVideoText(licensedVideoUrl);

            // 等待两者都返回结果
            CompletableFuture.allOf(faceMatchFuture, asrTextFuture).join();

            Boolean isFaceMatch = faceMatchFuture.get();
            String asrText = asrTextFuture.get();

            // 判断文本中是否包含了要求的关键字
            boolean hasKeyword = StrUtil.isNotBlank(asrText) && asrText.contains(AUTH_KEYWORD);

            // 综合判断得出结果
            if (isFaceMatch && hasKeyword) {
                return new Result(TrainingVideoEnum.AUTH_SUCCESS.code, null, null);
            } else {
                String reason = !isFaceMatch ? "人脸比对不一致" : "未检测到指定授权声明";
                // 此处假定 TrainingVideoEnum.AUTH_FAILED 对应的 code 是业务失败标识
                return new Result(TrainingVideoEnum.AUTH_FAILED.code, reason, reason);
            }
        } catch (Exception e) {
            // 捕获到阿里 API 断联等不可控因素的异常后，抛出运行时异常，通知上层不要 ACK
            log.error(">>>> 视频 {} 调用阿里实人认证/视频转文本失败或被阻断", video.getId(), e);
            throw new RuntimeException("调用第三方 API 失败或 DB 阻断，需要重试", e);
        }
    }

    /**
     * 步骤 B: 广播结果通知Web端
     */
    private void broadcastAuditResult(String taskId, Long videoId, String sseId, Result result) {
        try {
            AssetTrainingVideo video = assetTrainingVideoService.queryById(videoId);
            Long userId = video != null ? video.getUserId() : null;
            if (!SseNotifyTargets.canPush(userId, sseId)) {
                return;
            }
            VideoAuditNotifyMsg msg = new VideoAuditNotifyMsg();
            msg.setTaskId(taskId);
            msg.setVideoId(String.valueOf(videoId));
            msg.setStatus(result.getStatus());
            msg.setReason(result.getReason());
            msg.setReasonDetail(result.getReasonDetail());
            msg.setUserId(userId);
            msg.setSseId(sseId);

            redissonClient.getTopic(MqTopicConstants.TRAINING_VIDEO_LICENSE_RESULT).publish(JSON.toJSONString(msg));
            log.info(">>>> 视频 {} 广播审核结果成功, 当前状态: {}", videoId, result.getStatus());
        } catch (Exception e) {
            log.error(">>>> 视频 {} 广播审核结果失败", videoId, e);
        }
    }

    /**
     * 步骤 C: 提交给第三方SDK进行训练
     */
    private void submitForTraining(String sseId, AssetTrainingVideo video) {
        Long videoId = video.getId();
        log.info(">>>> 视频 {} 开始调用 Duix SDK 进行数字人训练...", videoId);

        try {
            TrainModelCommand command = TrainModelCommand.builder()
                    .videoUrl(video.getVideoUrl())
                    .modelName(StrUtil.isNotBlank(video.getName()) ? video.getName() : "数字人_" + videoId)
                    .build();

            var response = digitalHumanIntegration.trainModel(video.getDhProviderCode(), command);

            if (response != null && response.isSuccess() && response.getData() != null) {
                var data = response.getData();
                log.info(">>>> 视频 {} 数字人训练成功, modelId={}, audioUrl={}",
                        videoId, data.getModelId(), data.getReferenceAudioUrl());
                trainingVideoTrainResultHandler.persistTrainSuccess(video, data);
            } else {
                String errMsg = response != null ? response.getMessage() : "SDK返回为空";
                log.error(">>>> 视频 {} 数字人训练失败: {}", videoId, JSON.toJSONString(response));
                FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                        errMsg, FailReasonDomain.TRAINING_VIDEO);

                // 失败：更新 training_status = 2 (训练失败)
                assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                        .set(AssetTrainingVideo::getTrainingStatus, 2)
                        .set(AssetTrainingVideo::getErrorMsg, FailReasonCodec.toJson(
                                failPayload.getUserReason(),
                                failPayload.getSystemFailReason()))
                        .eq(AssetTrainingVideo::getId, videoId)
                );
                broadcastAuditResult(String.valueOf(videoId), videoId, sseId, new Result(
                        2,
                        "授权成功，但视频训练失败",
                        "授权成功，但视频训练失败：%s".formatted(failPayload.getSystemFailReason())));
            }
        } catch (Exception e) {
            log.error(">>>> 视频 {} 调用 Duix 训练接口抛出异常", videoId, e);
            FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                    e.getMessage(), FailReasonDomain.TRAINING_VIDEO);
            assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                    .set(AssetTrainingVideo::getTrainingStatus, 2)
                    .set(AssetTrainingVideo::getErrorMsg, FailReasonCodec.toJson(
                            failPayload.getUserReason(),
                            failPayload.getSystemFailReason()))
                    .eq(AssetTrainingVideo::getId, videoId)
            );
            broadcastAuditResult(String.valueOf(videoId), videoId, sseId, new Result(
                    2,
                    "授权成功，但视频训练失败",
                    "授权成功，但视频训练失败：%s".formatted(failPayload.getSystemFailReason())));

        }
    }


    /**
     * 内部辅助类：用于封装审核结果
     */
    @AllArgsConstructor
    @Data
    private static class Result {
        /**
         * 状态: 1 成功 2 失败
         **/
        private final Integer status;
        /**
         * 失败原因
         **/
        private final String reason;
        /**
         * 失败原因（详细）
         **/
        private String reasonDetail;

        public boolean isSuccess() {
            return ObjUtil.equals(status, 1);
        }
    }
}