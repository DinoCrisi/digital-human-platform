package com.lingying.digitalhuman.core.salescreative;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SalesCreativePipelineCodecTest {

    @Test
    void roundTripPreservesFlags() {
        SalesCreativePipelineContext ctx = new SalesCreativePipelineContext();
        ctx.setSseId("1|tab");
        ctx.setBrollReady(true);
        ctx.setMainVideoReady(false);
        ctx.setStage(SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO);

        String json = SalesCreativePipelineCodec.toJson(ctx);
        SalesCreativePipelineContext parsed = SalesCreativePipelineCodec.parse(json);

        assertTrue(parsed.isBrollReady());
        assertFalse(parsed.isMainVideoReady());
        assertTrue("1|tab".equals(parsed.getSseId()));
    }

    @Test
    void mergeProgressPreservesParallelBranchUpdates() {
        SalesCreativePipelineContext latest = new SalesCreativePipelineContext();
        latest.setMainVideoReady(true);
        latest.setMainVideoUrl("http://main.mp4");
        latest.setStage(SalesCreativePipelineContext.STAGE_WAIT_BROLL);

        SalesCreativePipelineContext incoming = new SalesCreativePipelineContext();
        incoming.setBrollReady(true);
        incoming.setStage(SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO);

        SalesCreativePipelineContext merged = SalesCreativePipelineCodec.mergeProgress(latest, incoming);

        assertTrue(merged.isMainVideoReady());
        assertTrue(merged.isBrollReady());
        assertEquals("http://main.mp4", merged.getMainVideoUrl());
        assertEquals(SalesCreativePipelineContext.STAGE_PROCESSING, merged.getStage());
    }
}
