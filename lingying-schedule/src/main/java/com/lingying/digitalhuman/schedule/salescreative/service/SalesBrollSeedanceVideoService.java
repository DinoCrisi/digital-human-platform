package com.lingying.digitalhuman.schedule.salescreative.service;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollSeedance2Properties;
import com.lingying.digitalhuman.schedule.salescreative.dto.BrollVideoGenerateItem;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollPlanFields;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollSeedance2HttpClient;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollTimelineAligner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 根据规划 JSON 中的 brollShots，调用 Seedance2 文生视频 API 生成空镜 mp4。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SalesBrollSeedanceVideoService {

    private final SalesBrollSeedance2Properties seedance2Properties;
    private final SalesBrollSeedance2HttpClient seedance2HttpClient;
    @Qualifier("salesBrollExecutor")
    private final Executor salesBrollExecutor;

    public List<BrollVideoGenerateItem> generateBrollVideos(JsonNode plan) {
        List<BrollVideoGenerateItem> results = new ArrayList<>();
        JsonNode shots = plan != null ? plan.path("brollShots") : null;
        if (shots == null || !shots.isArray() || shots.isEmpty()) {
            log.warn("[销售创作台·空镜] 规划中无 brollShots，跳过生视频");
            return results;
        }

        int planTotal = shots.size();
        int absoluteMax = seedance2Properties.getMaxBrollShotsPerBatch();
        int toGenerate = absoluteMax > 0 ? Math.min(planTotal, absoluteMax) : planTotal;
        if (absoluteMax > 0 && planTotal > absoluteMax) {
            log.info("[销售创作台·空镜] 规划中 {} 条空镜，绝对上限 {} 条，本次生成前 {} 条",
                    planTotal, absoluteMax, toGenerate);
        }

        boolean configured = seedance2Properties.isConfigured();
        if (!configured) {
            log.info("========== [销售创作台·空镜] Seedance2.0 配置为空，跳过真实生视频（仅输出提示词） ==========");
        } else {
            log.info("========== [销售创作台·空镜] 开始 Seedance2.0 空镜生视频，model={} baseUrl={}，本批 {} 条（规划 {} 条） ==========",
                    seedance2Properties.getModel(), seedance2Properties.getBaseUrl(), toGenerate, planTotal);
        }

        Iterator<JsonNode> it = shots.elements();
        int processed = 0;
        List<BrollVideoGenerateItem> pendingApi = new ArrayList<>();
        while (it.hasNext() && processed < toGenerate) {
            processed++;
            JsonNode shot = it.next();
            BrollVideoGenerateItem item = buildItemFromShot(shot);
            log.info("[销售创作台·空镜] shotId={} anchor={} durationSec={} prompt={}",
                    item.getShotId(), item.getScriptAnchor(),
                    item.getDurationSec(), item.getVideoPrompt());

            if (StrUtil.isBlank(item.getVideoPrompt())) {
                item.setStatus("failed");
                item.setMessage("videoPrompt 为空");
                results.add(item);
                continue;
            }

            if (!configured) {
                item.setStatus("stub");
                item.setMessage("Seedance2.0 未启用或未配置（sales.broll.seedance2.enabled=true 且 api-key/model/base-url 齐全），已跳过真实生视频");
                results.add(item);
                continue;
            }

            pendingApi.add(item);
            results.add(item);
        }

        if (!pendingApi.isEmpty()) {
            // 使用 pollMaxWaitMs + 余量作为 orTimeout，让内部 pollVideoUntilDone 的
            // 60 分钟轮询 deadline 完整生效，而不是被外层 orTimeout 提前截断
            long pollMaxWaitMs = seedance2Properties.getPollMaxWaitMs();
            // 额外留 10 分钟缓冲作为兜底安全网（防止 pollVideoUntilDone 因异常陷入死循环）
            long safetyMarginMs = Math.max(seedance2Properties.getPerShotTimeoutMs() - pollMaxWaitMs, 600_000L);
            long effectiveTimeoutMs = pollMaxWaitMs + safetyMarginMs;
            log.info("[销售创作台·空镜] 并行提交 {} 条空镜生视频任务，pollMaxWait={}ms 逐条兜底超时={}ms",
                    pendingApi.size(), pollMaxWaitMs, effectiveTimeoutMs);
            CompletableFuture<?>[] futures = pendingApi.stream()
                    .map(item -> CompletableFuture.runAsync(() -> generateOneVideo(item), salesBrollExecutor)
                            .orTimeout(effectiveTimeoutMs, TimeUnit.MILLISECONDS)
                            .exceptionally(ex -> {
                                if (!"success".equals(item.getStatus())) {
                                    item.setStatus("failed");
                                    item.setMessage("空镜视频生成超时（超过 " + effectiveTimeoutMs / 1000 + " 秒）");
                                    log.warn("[销售创作台·空镜] shotId={} 逐条兜底超时（{}ms），跳过并继续处理",
                                            item.getShotId(), effectiveTimeoutMs);
                                }
                                return null;
                            }))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(futures).join();
        }

        log.info("========== [销售创作台·空镜] 生视频批次结束，共 {} 条 ==========", results.size());
        return results;
    }

    private BrollVideoGenerateItem buildItemFromShot(JsonNode shot) {
        BrollVideoGenerateItem item = new BrollVideoGenerateItem();
        item.setShotId(shot.path("shotId").asText("broll-unknown"));
        if (shot.has("segmentIndex") && !shot.get("segmentIndex").isNull()) {
            item.setSegmentIndex(shot.get("segmentIndex").asInt());
        }
        item.setVideoPrompt(SalesBrollPlanFields.readVideoPrompt(shot));
        if (shot.has("insertStartFrame") && !shot.get("insertStartFrame").isNull()) {
            item.setInsertStartFrame(shot.get("insertStartFrame").asInt());
        }
        if (shot.has("insertEndFrame") && !shot.get("insertEndFrame").isNull()) {
            item.setInsertEndFrame(shot.get("insertEndFrame").asInt());
        }
        if (shot.has("startSec") && !shot.get("startSec").isNull()) {
            item.setInsertStartSec(shot.get("startSec").asDouble());
        }
        if (shot.has("endSec") && !shot.get("endSec").isNull()) {
            item.setInsertEndSec(shot.get("endSec").asDouble());
        }
        if (shot.has("durationSec") && !shot.get("durationSec").isNull()) {
            item.setDurationSec(shot.get("durationSec").asDouble());
        }
        item.setScriptAnchor(shot.path("scriptAnchor").asText(null));
        item.setDurationSec(resolveItemDurationSec(item));
        return item;
    }

    private double resolveItemDurationSec(BrollVideoGenerateItem item) {
        if (item.getDurationSec() != null && item.getDurationSec() > 0) {
            return item.getDurationSec();
        }
        if (item.getInsertStartSec() != null && item.getInsertEndSec() != null
                && item.getInsertEndSec() > item.getInsertStartSec()) {
            return item.getInsertEndSec() - item.getInsertStartSec();
        }
        if (item.getInsertStartFrame() != null && item.getInsertEndFrame() != null
                && item.getInsertEndFrame() >= item.getInsertStartFrame()) {
            return (item.getInsertEndFrame() - item.getInsertStartFrame() + 1) / 30.0;
        }
        if (StrUtil.isNotBlank(item.getScriptAnchor())) {
            return SalesBrollTimelineAligner.brollDurationForAnchor(item.getScriptAnchor());
        }
        return SalesBrollTimelineAligner.brollDurationForSpeechSegment(3.0);
    }

    private void generateOneVideo(BrollVideoGenerateItem item) {
        try {
            double requestedDur = resolveItemDurationSec(item);
            String videoUrl = seedance2HttpClient.generateBrollVideo(item.getVideoPrompt(), requestedDur);
            item.setStatus("success");
            item.setVideoUrl(videoUrl);
            item.setMessage("空镜生视频成功");
            log.info("[销售创作台·空镜] shotId={} 生视频成功 url={}", item.getShotId(), item.getVideoUrl());
        } catch (Exception e) {
            item.setStatus("failed");
            item.setMessage(e.getMessage());
            log.error("[销售创作台·空镜] shotId={} 生视频失败", item.getShotId(), e);
        }
    }
}
