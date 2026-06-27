package com.lingying.digitalhuman.core.support;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.constant.FastVideoTrainingType;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.VideoProject;

import java.util.Objects;

/**
 * 作品重试 / 补偿 resume：根据 create_type、fast_training_source 与字段现状决定 MQ topic。
 * 快速创作 V1（VIDEO_FAST_GENERATION_TASK）已废弃，不再投递该队列。
 */
public final class VideoProjectRetrySupport {

    private VideoProjectRetrySupport() {
    }

    public static final String MODE_AUTO = "auto";
    public static final String MODE_FORCE_NORMAL = "forceNormal";
    /** @deprecated 快速创作 V1 已废弃，传入时将抛出业务异常 */
    public static final String MODE_FORCE_FAST = "forceFast";
    public static final String MODE_FORCE_V2 = "forceV2";

    public enum RetryScenario {
        NORMAL,
        FAST_V2_EXISTING,
        FAST_V2_NEW_UPLOAD_PENDING,
        FAST_V2_NEW_UPLOAD_READY,
        LEGACY_FAST_INFERRED,
        SALES_CREATIVE
    }

    public static RetryScenario resolveScenario(VideoProject project) {
        if (project == null) {
            throw BusinessException.error("视频项目不存在");
        }
        Integer createType = project.getCreateType();
        if (Objects.equals(createType, VideoProjectCreateType.NORMAL)) {
            return RetryScenario.NORMAL;
        }
        if (Objects.equals(createType, VideoProjectCreateType.SALES_CREATIVE)) {
            return RetryScenario.SALES_CREATIVE;
        }
        if (Objects.equals(createType, VideoProjectCreateType.FAST)) {
            return resolveFastScenario(project);
        }
        return resolveLegacyScenario(project);
    }

    public static String resolveTopic(VideoProject project, String mode) {
        if (project == null) {
            throw BusinessException.error("视频项目不存在");
        }
        String m = StrUtil.blankToDefault(mode, MODE_AUTO);
        return switch (m) {
            case MODE_FORCE_FAST -> throw BusinessException.error("快速创作 V1 已废弃，请使用 mode=auto");
            case MODE_FORCE_NORMAL -> {
                if (Objects.equals(project.getCreateType(), VideoProjectCreateType.FAST)) {
                    throw BusinessException.error("当前作品为快速创作，不支持 forceNormal 重试");
                }
                yield MqTopicConstants.VIDEO_GENERATION_TASK;
            }
            case MODE_FORCE_V2 -> {
                if (Objects.equals(project.getCreateType(), VideoProjectCreateType.NORMAL)) {
                    throw BusinessException.error("当前作品为常规创作，不支持 forceV2 重试");
                }
                yield topicForScenario(resolveFastScenario(project));
            }
            case MODE_AUTO -> topicForScenario(resolveScenario(project));
            default -> throw BusinessException.error("不支持的 mode：" + m);
        };
    }

    public static String describeScenario(VideoProject project, String topic) {
        RetryScenario scenario = resolveScenario(project);
        if (Objects.equals(topic, MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK)) {
            return "fast-v2-new-upload-pending";
        }
        return switch (scenario) {
            case SALES_CREATIVE -> "sales-creative";
            case NORMAL -> "normal";
            case FAST_V2_EXISTING -> "fast-v2-existing";
            case FAST_V2_NEW_UPLOAD_READY -> "fast-v2-new-upload-ready";
            case FAST_V2_NEW_UPLOAD_PENDING -> "fast-v2-new-upload-pending";
            case LEGACY_FAST_INFERRED -> "legacy-fast-inferred";
        };
    }

    private static RetryScenario resolveFastScenario(VideoProject project) {
        Integer source = project.getFastTrainingSource();
        if (Objects.equals(source, FastVideoTrainingType.EXISTING)) {
            return RetryScenario.FAST_V2_EXISTING;
        }
        if (Objects.equals(source, FastVideoTrainingType.NEW_UPLOAD)) {
            return isTrainingPending(project)
                    ? RetryScenario.FAST_V2_NEW_UPLOAD_PENDING
                    : RetryScenario.FAST_V2_NEW_UPLOAD_READY;
        }
        return resolveLegacyScenario(project);
    }

    private static RetryScenario resolveLegacyScenario(VideoProject project) {
        if (project.getTrainingVideoId() != null && isTrainingPending(project)) {
            return RetryScenario.FAST_V2_NEW_UPLOAD_PENDING;
        }
        if (StrUtil.isNotBlank(project.getThirdpartyDhId())) {
            return RetryScenario.LEGACY_FAST_INFERRED;
        }
        if (project.getVoiceId() != null || project.getDigitalHumanId() != null) {
            return RetryScenario.NORMAL;
        }
        throw BusinessException.error("旧版作品缺少重试所需信息，请重新创作");
    }

    private static boolean isTrainingPending(VideoProject project) {
        return StrUtil.isBlank(project.getThirdpartyDhId());
    }

    private static String topicForScenario(RetryScenario scenario) {
        return switch (scenario) {
            case SALES_CREATIVE -> MqTopicConstants.SALES_CREATIVE_VIDEO_TASK;
            case FAST_V2_NEW_UPLOAD_PENDING -> MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK;
            case NORMAL, FAST_V2_EXISTING, FAST_V2_NEW_UPLOAD_READY, LEGACY_FAST_INFERRED ->
                    MqTopicConstants.VIDEO_GENERATION_TASK;
        };
    }
}
