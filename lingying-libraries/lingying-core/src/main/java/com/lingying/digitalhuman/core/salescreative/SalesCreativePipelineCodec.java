package com.lingying.digitalhuman.core.salescreative;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;

/**
 * pipeline_context 编解码。
 */
public final class SalesCreativePipelineCodec {

    private SalesCreativePipelineCodec() {
    }

    public static SalesCreativePipelineContext parse(String json) {
        if (StrUtil.isBlank(json)) {
            return new SalesCreativePipelineContext();
        }
        try {
            SalesCreativePipelineContext ctx = JSON.parseObject(json, SalesCreativePipelineContext.class);
            return ctx != null ? ctx : new SalesCreativePipelineContext();
        } catch (Exception e) {
            return new SalesCreativePipelineContext();
        }
    }

    public static String toJson(SalesCreativePipelineContext ctx) {
        if (ctx == null) {
            return JSON.toJSONString(new SalesCreativePipelineContext());
        }
        if (ctx.getVersion() <= 0) {
            ctx.setVersion(SalesCreativePipelineContext.VERSION);
        }
        return JSON.toJSONString(ctx);
    }

    /**
     * 合并并行分支写入：以 DB 最新 {@code latest} 为底，叠加 {@code incoming} 的增量，避免互相覆盖。
     */
    public static SalesCreativePipelineContext mergeProgress(SalesCreativePipelineContext latest,
                                                             SalesCreativePipelineContext incoming) {
        SalesCreativePipelineContext base = latest != null ? latest : new SalesCreativePipelineContext();
        if (incoming == null) {
            return base;
        }
        SalesCreativePipelineContext merged = parse(toJson(base));

        if (incoming.isMainVideoReady()) {
            merged.setMainVideoReady(true);
            if (StrUtil.isNotBlank(incoming.getMainVideoUrl())) {
                merged.setMainVideoUrl(incoming.getMainVideoUrl());
            }
        }
        if (incoming.isBrollReady()) {
            merged.setBrollReady(true);
            if (incoming.getBrollInserts() != null && !incoming.getBrollInserts().isEmpty()) {
                merged.setBrollInserts(incoming.getBrollInserts());
            }
        }
        if (StrUtil.isNotBlank(incoming.getSseId())) {
            merged.setSseId(incoming.getSseId());
        }
        if (incoming.getTimelineFps() != null && incoming.getTimelineFps() > 0) {
            merged.setTimelineFps(incoming.getTimelineFps());
        }
        if (incoming.getDigitalHumanId() != null) {
            merged.setDigitalHumanId(incoming.getDigitalHumanId());
        }
        if (StrUtil.isNotBlank(incoming.getStage())) {
            merged.setStage(incoming.getStage());
        }
        if (merged.isBrollReady() && merged.isMainVideoReady()
                && (SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO.equals(merged.getStage())
                || SalesCreativePipelineContext.STAGE_WAIT_BROLL.equals(merged.getStage()))) {
            merged.setStage(SalesCreativePipelineContext.STAGE_PROCESSING);
        }
        return merged;
    }
}
