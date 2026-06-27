package com.lingying.digitalhuman.schedule.salescreative;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 销售创作台：PROCESSING 长时间无进展时的续跑判定（补偿 / resume 共用）。
 */
public final class SalesCreativeStaleRecovery {

    public static final int DEFAULT_STALE_PROCESSING_MINUTES = 10;

    private SalesCreativeStaleRecovery() {
    }

    /**
     * 无 thirdpartyTaskId 且 PROCESSING 超时、仍缺空镜或口播中间态时，应投 {@code SALES_CREATIVE_RESUME_TASK}。
     */
    public static boolean shouldUseResumeTopic(VideoProject project, int staleProcessingMinutes) {
        if (!isSalesCreative(project)) {
            return false;
        }
        if (StrUtil.isNotBlank(project.getThirdpartyTaskId())) {
            return false;
        }
        SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(project.getPipelineContext());
        return isStaleProcessing(project, ctx, staleProcessingMinutes) && needsBranchRecovery(project, ctx);
    }

    public static boolean isStaleProcessing(VideoProject project, SalesCreativePipelineContext ctx,
                                            int staleProcessingMinutes) {
        if (project == null || ctx == null) {
            return false;
        }
        if (!SalesCreativePipelineContext.STAGE_PROCESSING.equals(ctx.getStage())) {
            return false;
        }
        LocalDateTime updatedAt = project.getUpdatedAt();
        if (updatedAt == null) {
            return false;
        }
        int minutes = Math.max(1, staleProcessingMinutes);
        return updatedAt.isBefore(LocalDateTime.now().minusMinutes(minutes));
    }

    /**
     * 是否仍需重跑空镜分支和/或口播分支（合成终态除外）。
     */
    public static boolean needsBranchRecovery(VideoProject project, SalesCreativePipelineContext ctx) {
        if (project == null || ctx == null) {
            return false;
        }
        if (ctx.isMainVideoReady() && ctx.isBrollReady()) {
            return false;
        }
        if (SalesCreativePipelineContext.STAGE_COMPOSING.equals(ctx.getStage())
                || SalesCreativePipelineContext.STAGE_DONE.equals(ctx.getStage())
                || SalesCreativePipelineContext.STAGE_FAILED.equals(ctx.getStage())) {
            return false;
        }
        if (!ctx.isBrollReady()) {
            return true;
        }
        return !ctx.isMainVideoReady() && StrUtil.isBlank(project.getThirdpartyTaskId());
    }

    private static boolean isSalesCreative(VideoProject project) {
        return project != null && Objects.equals(project.getCreateType(), VideoProjectCreateType.SALES_CREATIVE);
    }
}
