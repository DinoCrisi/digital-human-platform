package com.lingying.digitalhuman.common.trace;

import cn.hutool.core.util.StrUtil;
import org.slf4j.MDC;

import java.util.Map;

/**
 * 业务链路 MDC：大业务 ID + 子步骤 + 当前实体 ID，便于跨 MQ/线程池串联日志。
 */
public final class BizTraceContext {

    public static final String MDC_ROOT_TYPE = "bizRootType";
    public static final String MDC_ROOT_ID = "bizRootId";
    public static final String MDC_STEP = "bizStep";
    public static final String MDC_ENTITY_ID = "bizEntityId";

    private BizTraceContext() {
    }

    /**
     * 大业务编排（如 fast-v2）：根 ID 为 projectId，实体 ID 为 trainingVideoId 等。
     */
    public static void set(BizRootType rootType, Long rootId, BizStep step, Long entityId) {
        clear();
        if (rootType != null) {
            MDC.put(MDC_ROOT_TYPE, rootType.name());
        }
        if (rootId != null) {
            MDC.put(MDC_ROOT_ID, String.valueOf(rootId));
        }
        if (step != null) {
            MDC.put(MDC_STEP, step.name());
        }
        if (entityId != null) {
            MDC.put(MDC_ENTITY_ID, String.valueOf(entityId));
        }
    }

    /**
     * 仅视频作品维度（无训练实体）。
     */
    public static void setProject(BizRootType rootType, Long projectId, BizStep step) {
        set(rootType, projectId, step, null);
    }

    /**
     * 纯训练视频：只打实体 ID，不设大业务根。
     */
    public static void setTrainingOnly(Long trainingVideoId) {
        clear();
        if (trainingVideoId != null) {
            MDC.put(MDC_ROOT_TYPE, BizRootType.TRAINING_VIDEO.name());
            MDC.put(MDC_ENTITY_ID, String.valueOf(trainingVideoId));
        }
    }

    public static void setSalesCreative(Long projectId, BizStep step, Long entityId) {
        set(BizRootType.SALES_CREATIVE, projectId, step, entityId);
    }

    public static void setDigitalHuman(Long digitalHumanId, BizStep step) {
        set(BizRootType.DIGITAL_HUMAN, digitalHumanId, step, null);
    }

    public static void setVoice(Long voiceId, BizStep step) {
        set(BizRootType.VOICE_ASSET, voiceId, step, null);
    }

    public static void setAudioSynth(String taskId, BizStep step, Long voiceId) {
        clear();
        MDC.put(MDC_ROOT_TYPE, BizRootType.AUDIO_SYNTHESIS.name());
        if (StrUtil.isNotBlank(taskId)) {
            MDC.put(MDC_ROOT_ID, taskId.trim());
        }
        if (step != null) {
            MDC.put(MDC_STEP, step.name());
        }
        if (voiceId != null) {
            MDC.put(MDC_ENTITY_ID, String.valueOf(voiceId));
        }
    }

    public static void setTextGenImage(Long imgTaskId, BizStep step) {
        set(BizRootType.TEXT_GEN_IMAGE, imgTaskId, step, null);
    }

    public static String formatDigitalHumanId(Long digitalHumanId) {
        return digitalHumanId != null ? "digitalHumanId=" + digitalHumanId : "";
    }

    public static String formatVoiceId(Long voiceId) {
        return voiceId != null ? "voiceId=" + voiceId : "";
    }

    public static void clear() {
        MDC.remove(MDC_ROOT_TYPE);
        MDC.remove(MDC_ROOT_ID);
        MDC.remove(MDC_STEP);
        MDC.remove(MDC_ENTITY_ID);
    }

    /**
     * 在子线程/线程池中执行时复制当前 MDC 并在结束后清理副本。
     */
    public static Runnable wrap(Runnable task) {
        Map<String, String> parent = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            try {
                if (parent == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(parent);
                }
                task.run();
            } finally {
                if (previous == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        };
    }

    /**
     * 日志后缀：显式带上 ID（与 MDC 双保险，兼容未改 pattern 的环境）。
     */
    public static String formatIds(Long projectId, Long trainingVideoId) {
        if (projectId != null && trainingVideoId != null) {
            return "projectId=" + projectId + ", trainingVideoId=" + trainingVideoId;
        }
        if (projectId != null) {
            return "projectId=" + projectId;
        }
        if (trainingVideoId != null) {
            return "trainingVideoId=" + trainingVideoId;
        }
        return "";
    }

    public static String rootIdFromMdc() {
        return StrUtil.blankToDefault(MDC.get(MDC_ROOT_ID), "");
    }

    public static boolean hasRoot() {
        return StrUtil.isNotBlank(MDC.get(MDC_ROOT_ID));
    }
}
