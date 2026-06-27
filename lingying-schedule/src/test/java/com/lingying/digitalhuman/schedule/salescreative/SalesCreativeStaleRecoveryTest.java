package com.lingying.digitalhuman.schedule.salescreative;

import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SalesCreativeStaleRecoveryTest {

    @Test
    void shouldUseResumeTopic_whenProcessingStaleAndNoBroll() {
        VideoProject project = salesProject(LocalDateTime.now().minusMinutes(15));
        SalesCreativePipelineContext ctx = new SalesCreativePipelineContext();
        ctx.setStage(SalesCreativePipelineContext.STAGE_PROCESSING);
        project.setPipelineContext(SalesCreativePipelineCodec.toJson(ctx));

        assertTrue(SalesCreativeStaleRecovery.shouldUseResumeTopic(project, 10));
    }

    @Test
    void shouldUseResumeTopic_falseWhenRecentlyUpdated() {
        VideoProject project = salesProject(LocalDateTime.now().minusMinutes(2));
        SalesCreativePipelineContext ctx = new SalesCreativePipelineContext();
        ctx.setStage(SalesCreativePipelineContext.STAGE_PROCESSING);
        project.setPipelineContext(SalesCreativePipelineCodec.toJson(ctx));

        assertFalse(SalesCreativeStaleRecovery.shouldUseResumeTopic(project, 10));
    }

    @Test
    void needsBranchRecovery_falseWhenBothReady() {
        VideoProject project = salesProject(LocalDateTime.now().minusMinutes(20));
        SalesCreativePipelineContext ctx = new SalesCreativePipelineContext();
        ctx.setStage(SalesCreativePipelineContext.STAGE_PROCESSING);
        ctx.setBrollReady(true);
        ctx.setMainVideoReady(true);
        project.setPipelineContext(SalesCreativePipelineCodec.toJson(ctx));

        assertFalse(SalesCreativeStaleRecovery.needsBranchRecovery(project, ctx));
    }

    private static VideoProject salesProject(LocalDateTime updatedAt) {
        VideoProject project = new VideoProject();
        project.setId(1L);
        project.setCreateType(VideoProjectCreateType.SALES_CREATIVE);
        project.setUpdatedAt(updatedAt);
        return project;
    }
}
