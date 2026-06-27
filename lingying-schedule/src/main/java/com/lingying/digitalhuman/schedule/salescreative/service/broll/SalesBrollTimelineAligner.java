package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeInsert;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollSpeechSegment;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollTranscriptResult;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollWordTimestamp;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 按口播原文中 scriptAnchor 的字/句位置，映射到成片时间轴上的插入区间。
 */
@Slf4j
public final class SalesBrollTimelineAligner {

    private static final Pattern SENTENCE_SPLIT = Pattern.compile(SalesBrollSelectionValidator.SCRIPT_CLAUSE_DELIMITER_REGEX);
    private static final Pattern PUNCT = Pattern.compile("[，。！？、；：'\"（）\\[\\]【】\\s]+");
    private static final double DEFAULT_CHARS_PER_SEC = 3.6;
    /** 单条空镜最短时长（秒） */
    public static final double BROLL_DURATION_MIN_SEC = 2.0;
    /** 单条空镜最长时长（秒） */
    public static final double BROLL_DURATION_MAX_SEC = 3.0;
    /**
     * @deprecated 请使用 {@link #brollDurationForAnchor(String)}；保留仅为兼容旧引用。
     */
    @Deprecated
    public static final double BROLL_DURATION_SEC = BROLL_DURATION_MAX_SEC;
    /** 片头/片尾保留 talking_head 的时长（秒） */
    public static final double HOOK_TAIL_RESERVE_SEC = 2.5;
    /**
     * 口播相对「纯字数线性映射」略慢，用于规划阶段时长估算（合成阶段会用真实成片时长重算）。
     */
    private static final double SPEECH_PACE_BIAS = 1.08;
    /**
     * 在 scriptAnchor 片段内的切入比例：短 anchor 略靠前，长句靠中后段，避免空镜早于口播意象。
     */
    private static final double ANCHOR_INTRUSION_RATIO_SHORT = 0.32;
    private static final double ANCHOR_INTRUSION_RATIO_LONG = 0.40;
    private static final int ANCHOR_SHORT_CHAR_LEN = 12;
    /** 合成观感上画面略滞后于 TTS 起音，用于与口播听感对齐（秒） */
    private static final double TTS_VISUAL_LAG_SEC = 0.18;
    /** 关键词触发切入时的视觉滞后（秒） */
    private static final double KEYWORD_VISUAL_LAG_SEC = 0.12;
    /** 顶推后相对理想插入点允许的最大漂移（秒） */
    private static final double MAX_DRIFT_SEC = 2.5;
    /** 实际插入点晚于 anchor 结束超过该阈值则跳过本条空镜 */
    private static final double LATE_AFTER_ANCHOR_SEC = 0.8;
    /** 句级 fallback：在整句口播进度中的切入比例 */
    private static final double SENTENCE_INTRUSION_RATIO = 0.48;
    /** 字粒度听写 anchor 起点与线性估时偏差超过此阈值则采用线性 */
    private static final double WORD_LINEAR_MAX_DEVIATION_SEC = 5.0;
    /** 实际区间重叠超过此阈值则跳过后者 */
    private static final double HARD_OVERLAP_SEC = 0.5;
    /** 片尾末条空镜与成片结束的预留（秒），用于尾部分配 */
    private static final double TAIL_SLOT_END_MARGIN_SEC = 0.3;
    /** 规划阶段：空镜插入总时长占成片时长的目标比例（较保守，避免时间轴挤爆） */
    public static final double BROLL_TARGET_RATIO = 0.35;
    /** 规划阶段：空镜占比允许偏差 */
    public static final double BROLL_TARGET_RATIO_TOLERANCE = 0.10;
    /** 相邻空镜在成片时间轴上的最小间隔（秒） */
    public static final double MIN_BROLL_GAP_SEC = 2.0;
    /** 规划阶段：单条空镜平均时长（2~3 秒的均值，用于条数估算） */
    public static final double BROLL_AVG_DURATION_SEC =
            (BROLL_DURATION_MIN_SEC + BROLL_DURATION_MAX_SEC) / 2.0;

    /**
     * 空镜条数规划结果：先估算成片时长，再按空镜总时长约占 50% 推导目标条数。
     */
    public record BrollShotCountPlan(
            double estimatedVideoSec,
            double targetBrollTotalSec,
            int recommendedShotCount,
            int maxFitOnTimeline
    ) {
    }

    private SalesBrollTimelineAligner() {
    }

    /** 单条空镜展示与 Seedance 生成时长（秒）：按 anchor 文案长度在 2~3 秒间取值。 */
    public static double brollDurationForSpeechSegment(double speechSegmentSec) {
        return BROLL_DURATION_MAX_SEC;
    }

    /**
     * 根据选段 anchor 文案长度决定空镜时长：较短摘录 2 秒，较长摘录 3 秒。
     * 阈值与 {@link #ANCHOR_SHORT_CHAR_LEN} 一致（去标点后的字数）。
     */
    public static double brollDurationForAnchor(String anchor) {
        int len = normalizeKey(anchor).length();
        if (len <= 0) {
            return BROLL_DURATION_MIN_SEC;
        }
        return len <= ANCHOR_SHORT_CHAR_LEN ? BROLL_DURATION_MIN_SEC : BROLL_DURATION_MAX_SEC;
    }

    public static int brollDurationSecondsForAnchor(String anchor) {
        return (int) Math.round(brollDurationForAnchor(anchor));
    }

    public static double estimateDurationSec(String scriptText) {
        int weight = scriptWeight(scriptText);
        if (weight <= 0) {
            return 10.0;
        }
        return Math.max(6.0, (weight / DEFAULT_CHARS_PER_SEC) * SPEECH_PACE_BIAS);
    }

    /**
     * 根据口播文案估算成片时长，并规划空镜条数（空镜总时长约占成片 35%，且不超过时间轴密度上限）。
     */
    public static BrollShotCountPlan planBrollShotCount(String scriptText) {
        if (StrUtil.isBlank(scriptText)) {
            return new BrollShotCountPlan(0, 0, 0, 0);
        }
        double videoSec = estimateDurationSec(scriptText);
        double targetBrollSec = videoSec * BROLL_TARGET_RATIO;
        int byRatio = (int) Math.round(targetBrollSec / BROLL_AVG_DURATION_SEC);
        int maxFit = maxShotsFitOnTimeline(scriptText, videoSec);
        int count = Math.max(1, Math.min(byRatio, maxFit));
        return new BrollShotCountPlan(videoSec, targetBrollSec, count, maxFit);
    }

    /**
     * 时间轴上最多能排下多少条空镜（平均 2.5 秒/条 + 相邻最小间隔 {@link #MIN_BROLL_GAP_SEC}）。
     */
    public static int maxShotsFitOnTimeline(String scriptText, double videoDurationSec) {
        if (videoDurationSec <= 0) {
            return 1;
        }
        double usable = Math.max(0, videoDurationSec - 2 * HOOK_TAIL_RESERVE_SEC);
        if (usable < BROLL_DURATION_MIN_SEC) {
            return 1;
        }
        int n = (int) Math.floor((usable + MIN_BROLL_GAP_SEC)
                / (BROLL_AVG_DURATION_SEC + MIN_BROLL_GAP_SEC));
        return Math.max(1, n);
    }

    /** @deprecated 请使用 {@link #maxShotsFitOnTimeline(String, double)} */
    @Deprecated
    public static int maxShotsFitOnTimeline(double videoDurationSec) {
        return maxShotsFitOnTimeline(null, videoDurationSec);
    }

    /** 口播中相邻分句之间的平均时长（秒），用于规划阶段间隔估算。 */
    public static double estimateAverageClauseSec(String scriptText, double videoDurationSec) {
        if (videoDurationSec <= 0) {
            return 2.0;
        }
        if (StrUtil.isBlank(scriptText)) {
            return Math.max(1.5, videoDurationSec / 8.0);
        }
        List<SentenceSpan> spans = splitScript(scriptText);
        if (spans.isEmpty()) {
            return Math.max(1.5, videoDurationSec / 8.0);
        }
        if (spans.size() == 1) {
            int weight = scriptWeight(scriptText);
            int estimatedClauseCount = Math.max(1, (int) Math.ceil(weight / 15.0));
            return Math.max(0.8, videoDurationSec / estimatedClauseCount);
        }
        return Math.max(0.8, videoDurationSec / spans.size());
    }

    /**
     * 两条空镜之间在成片时间轴上的最小间隔（固定 {@link #MIN_BROLL_GAP_SEC} 秒）。
     */
    public static double estimateMinClauseGapSec(String scriptText, String prevAnchor, String curAnchor,
                                                 double videoDurationSec) {
        return MIN_BROLL_GAP_SEC;
    }

    /** 按字数线性映射，估算 anchor 在成片上的起止时间（秒）。 */
    public static double estimateAnchorStartSec(String scriptText, String anchor, double videoDurationSec) {
        double[] range = computeLinearAnchorTimes(scriptText, anchor, videoDurationSec);
        return range == null ? 0 : range[0];
    }

    public static double estimateAnchorEndSec(String scriptText, String anchor, double videoDurationSec) {
        double[] range = computeLinearAnchorTimes(scriptText, anchor, videoDurationSec);
        return range == null ? videoDurationSec : range[1];
    }

    /** 与合成阶段 {@link #clampInsertStartSec} 一致的片头最小插入点（秒）。 */
    public static double hookReserveSec(double videoDurationSec) {
        return computeMinStart(videoDurationSec);
    }

    /**
     * 规划阶段估算空镜实际插入起点（含 anchor 内切入比例、TTS 滞后与片头/片尾 clamp），与合成对齐规则一致。
     */
    public static double estimatePlanningInsertStartSec(String scriptText, String anchor, double videoDurationSec) {
        if (videoDurationSec <= 0 || StrUtil.isBlank(anchor)) {
            return 0;
        }
        double anchorStart = estimateAnchorStartSec(scriptText, anchor, videoDurationSec);
        double anchorEnd = estimateAnchorEndSec(scriptText, anchor, videoDurationSec);
        double anchorSpanSec = Math.max(0.08, anchorEnd - anchorStart);
        int anchorLen = normalizeKey(anchor).length();
        double intrusionRatio = anchorLen <= ANCHOR_SHORT_CHAR_LEN
                ? ANCHOR_INTRUSION_RATIO_SHORT
                : ANCHOR_INTRUSION_RATIO_LONG;
        double rawIdealStartSec = anchorStart + anchorSpanSec * intrusionRatio + TTS_VISUAL_LAG_SEC;
        return clampInsertStartSec(rawIdealStartSec, videoDurationSec);
    }

    /** anchor 口播起点是否落在片头钩子保留区内（规划阶段应跳过）。 */
    public static boolean isHookZoneAnchor(String scriptText, String anchor, double videoDurationSec) {
        if (videoDurationSec <= 0 || StrUtil.isBlank(anchor)) {
            return false;
        }
        return estimateAnchorStartSec(scriptText, anchor, videoDurationSec) < hookReserveSec(videoDurationSec);
    }

    /** 规划 JSON：按口播估算总时长，重算 brollShots 与对应 broll segment 的帧区间 */
    public static void applyToPlan(ObjectNode planRoot, String scriptText, int fps) {
        if (planRoot == null || StrUtil.isBlank(scriptText)) {
            return;
        }
        double videoDuration = planRoot.path("estimatedTotalSec").asDouble(0);
        if (videoDuration <= 0) {
            videoDuration = estimateDurationSec(scriptText);
            planRoot.put("estimatedTotalSec", videoDuration);
        }
        applyInternal(planRoot, scriptText, videoDuration, fps, true);
    }

    /** 合成前：按口播成片真实时长，重算 insert 帧区间（字数线性 fallback） */
    public static void applyToInserts(List<SalesBrollComposeInsert> inserts, String scriptText,
                                      double videoDurationSec, int fps) {
        if (inserts == null || inserts.isEmpty() || StrUtil.isBlank(scriptText) || videoDurationSec <= 0) {
            return;
        }
        List<Slot> slots = new ArrayList<>();
        for (SalesBrollComposeInsert insert : sortInsertsByShotId(inserts)) {
            String anchor = StrUtil.blankToDefault(insert.getScriptAnchor(), "");
            Slot slot = computeSlot(scriptText, anchor, videoDurationSec, fps, insert.getShotId());
            slot.shotId = insert.getShotId();
            slots.add(slot);
        }
        finalizeSlotTimeline(slots, scriptText, videoDurationSec, fps);
        applyAlignedSlots(inserts, slots);
    }

    /**
     * 合成前：优先字粒度听写，其次语义分段，最后回退字数线性对齐。
     */
    public static void applyToInsertsWithTranscriptResult(List<SalesBrollComposeInsert> inserts,
                                                          String scriptText,
                                                          SalesBrollTranscriptResult transcript,
                                                          double videoDurationSec,
                                                          int fps) {
        if (inserts == null || inserts.isEmpty() || videoDurationSec <= 0) {
            return;
        }
        if (transcript != null && transcript.hasWords()) {
            applyToInsertsWithWords(inserts, scriptText, transcript.getWords(), videoDurationSec, fps);
            return;
        }
        if (transcript != null && transcript.hasSegments()) {
            applyToInsertsWithSegments(inserts, scriptText, transcript.getSegments(), videoDurationSec, fps);
            return;
        }
        if (StrUtil.isNotBlank(scriptText)) {
            log.warn("[销售创作台·空镜对齐] 听写结果为空，回退字数线性对齐");
            applyToInserts(inserts, scriptText, videoDurationSec, fps);
        }
    }

    /** 字/词级听写时间戳对齐 anchor */
    public static void applyToInsertsWithWords(List<SalesBrollComposeInsert> inserts,
                                               String scriptText,
                                               List<SalesBrollWordTimestamp> words,
                                               double videoDurationSec,
                                               int fps) {
        if (inserts == null || inserts.isEmpty() || words == null || words.isEmpty() || videoDurationSec <= 0) {
            return;
        }
        NormalizedTranscript transcript = buildNormalizedTranscript(words);
        int searchFromNormIdx = 0;
        List<Slot> slots = new ArrayList<>();
        for (SalesBrollComposeInsert insert : sortInsertsByShotId(inserts)) {
            String anchor = StrUtil.blankToDefault(insert.getScriptAnchor(), "");
            Slot slot = computeSlotFromWordsOrdered(transcript, words, anchor, scriptText,
                    videoDurationSec, fps, insert.getShotId(), searchFromNormIdx);
            if (slot.matchEndNormIdx >= 0) {
                searchFromNormIdx = slot.matchEndNormIdx + 1;
            }
            slot.shotId = insert.getShotId();
            slots.add(slot);
        }
        finalizeSlotTimeline(slots, scriptText, videoDurationSec, fps);
        applyAlignedSlots(inserts, slots);
    }

    /** 语义分段听写时间戳对齐 anchor */
    public static void applyToInsertsWithSegments(List<SalesBrollComposeInsert> inserts,
                                                  String scriptText,
                                                  List<SalesBrollSpeechSegment> segments,
                                                  double videoDurationSec,
                                                  int fps) {
        if (inserts == null || inserts.isEmpty() || segments == null || segments.isEmpty() || videoDurationSec <= 0) {
            return;
        }
        int searchFromSegmentIdx = 0;
        List<Slot> slots = new ArrayList<>();
        for (SalesBrollComposeInsert insert : sortInsertsByShotId(inserts)) {
            String anchor = StrUtil.blankToDefault(insert.getScriptAnchor(), "");
            SegmentMatchResult segResult = computeSlotFromSegmentsOrdered(segments, anchor, scriptText,
                    videoDurationSec, fps, insert.getShotId(), searchFromSegmentIdx);
            if (segResult.nextSegmentIdx() > searchFromSegmentIdx) {
                searchFromSegmentIdx = segResult.nextSegmentIdx();
            }
            Slot slot = segResult.slot();
            slot.shotId = insert.getShotId();
            slots.add(slot);
        }
        finalizeSlotTimeline(slots, scriptText, videoDurationSec, fps);
        applyAlignedSlots(inserts, slots);
    }

    /** 过滤无法对齐的空镜，按 shotId 写回帧区间 */
    private static void applyAlignedSlots(List<SalesBrollComposeInsert> inserts, List<Slot> slots) {
        java.util.Map<String, Slot> byShotId = new java.util.HashMap<>();
        for (Slot slot : slots) {
            if (StrUtil.isNotBlank(slot.shotId)) {
                byShotId.put(slot.shotId, slot);
            }
        }
        List<SalesBrollComposeInsert> kept = new ArrayList<>();
        for (SalesBrollComposeInsert insert : inserts) {
            Slot slot = byShotId.get(insert.getShotId());
            if (slot == null) {
                continue;
            }
            if (slot.skipped) {
                log.warn("[销售创作台·空镜对齐] 跳过无法对齐的空镜 shotId={} anchor={}",
                        insert.getShotId(), abbreviate(slot.anchor));
                continue;
            }
            insert.setInsertStartFrame(slot.startFrame);
            insert.setInsertEndFrame(slot.endFrame);
            kept.add(insert);
            log.info("[销售创作台·空镜对齐] shotId={} anchor={} idealStart={}s actualStart={}s anchorEnd={}s sec=[{}-{}] frames=[{}-{}]",
                    slot.shotId, abbreviate(slot.anchor), round2(slot.idealStartSec), round2(slot.startSec),
                    round2(slot.anchorEndSec), round2(slot.startSec), round2(slot.endSec),
                    slot.startFrame, slot.endFrame);
        }
        inserts.clear();
        inserts.addAll(kept);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static void finalizeSlotTimeline(List<Slot> slots, String scriptText,
                                             double videoDurationSec, int fps) {
        distributeTailClampedSlots(slots, scriptText, videoDurationSec, fps);
        resolveOverlaps(slots, scriptText, videoDurationSec, fps);
        rejectHardOverlappingSlots(slots);
    }

    private static List<SalesBrollComposeInsert> sortInsertsByShotId(List<SalesBrollComposeInsert> inserts) {
        List<SalesBrollComposeInsert> ordered = new ArrayList<>(inserts);
        ordered.sort(Comparator.comparingInt(SalesBrollTimelineAligner::shotIdOrderKey)
                .thenComparing(SalesBrollComposeInsert::getShotId, Comparator.nullsLast(String::compareTo)));
        return ordered;
    }

    private static int shotIdOrderKey(SalesBrollComposeInsert insert) {
        String shotId = insert == null ? "" : StrUtil.blankToDefault(insert.getShotId(), "");
        if (shotId.startsWith("broll-")) {
            try {
                return Integer.parseInt(shotId.substring("broll-".length()));
            } catch (NumberFormatException ignored) {
                return Integer.MAX_VALUE;
            }
        }
        return Integer.MAX_VALUE;
    }

    private record NormalizedTranscript(String normTranscript, List<Integer> normToWordIdx) {
    }

    private record WordMatch(int startIdx, int endIdx, int endNormCharIdx) {
    }

    private record SegmentMatchResult(Slot slot, int nextSegmentIdx) {
    }

    private static NormalizedTranscript buildNormalizedTranscript(List<SalesBrollWordTimestamp> words) {
        StringBuilder normBuilder = new StringBuilder();
        List<Integer> normToWordIdx = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            String normWord = normalizeKey(words.get(i).getText());
            for (int c = 0; c < normWord.length(); c++) {
                normBuilder.append(normWord.charAt(c));
                normToWordIdx.add(i);
            }
        }
        return new NormalizedTranscript(normBuilder.toString(), normToWordIdx);
    }

    private static Slot computeSlotFromWordsOrdered(NormalizedTranscript transcript,
                                                    List<SalesBrollWordTimestamp> words,
                                                    String anchor,
                                                    String scriptText,
                                                    double videoDurationSec,
                                                    int fps,
                                                    String shotId,
                                                    int searchFromNormIdx) {
        WordMatch match = findAnchorInWordsFrom(transcript, anchor, searchFromNormIdx);
        if (match != null) {
            double wordAnchorStart = words.get(match.startIdx()).getStartSec();
            double wordAnchorEnd = words.get(match.endIdx()).getEndSec();
            double[] linearTimes = computeLinearAnchorTimes(scriptText, anchor, videoDurationSec);
            if (linearTimes != null
                    && wordAnchorStart - linearTimes[0] > WORD_LINEAR_MAX_DEVIATION_SEC) {
                log.warn("[销售创作台·空镜对齐] 字粒度 anchor 晚于线性估时过多，采用线性 shotId={} anchor={} "
                                + "wordAnchorStart={}s linearAnchorStart={}s",
                        shotId, abbreviate(anchor), round2(wordAnchorStart), round2(linearTimes[0]));
                return computeSlot(scriptText, anchor, videoDurationSec, fps, shotId);
            }
            Slot slot = slotFromAnchorTimes(anchor, wordAnchorStart, wordAnchorEnd, videoDurationSec, fps, words);
            slot.matchEndNormIdx = match.endNormCharIdx();
            return slot;
        }
        log.warn("[销售创作台·空镜对齐] 字粒度未匹配 anchor，尝试语义分段/线性 fallback shotId={} anchor={}",
                shotId, abbreviate(anchor));
        if (StrUtil.isNotBlank(scriptText)) {
            return computeSlot(scriptText, anchor, videoDurationSec, fps, shotId);
        }
        return defaultSlot(videoDurationSec, fps, anchor);
    }

    private static SegmentMatchResult computeSlotFromSegmentsOrdered(List<SalesBrollSpeechSegment> segments,
                                                                     String anchor,
                                                                     String scriptText,
                                                                     double videoDurationSec,
                                                                     int fps,
                                                                     String shotId,
                                                                     int searchFromSegmentIdx) {
        String normAnchor = normalizeKey(anchor);
        if (!normAnchor.isEmpty()) {
            for (int i = Math.max(0, searchFromSegmentIdx); i < segments.size(); i++) {
                SalesBrollSpeechSegment seg = segments.get(i);
                String normSeg = normalizeKey(seg.getText());
                if (normSeg.isEmpty()) {
                    continue;
                }
                if (normSeg.contains(normAnchor) || normAnchor.contains(normSeg)) {
                    double[] linearTimes = computeLinearAnchorTimes(scriptText, anchor, videoDurationSec);
                    if (linearTimes != null
                            && seg.getStartSec() - linearTimes[0] > WORD_LINEAR_MAX_DEVIATION_SEC) {
                        log.warn("[销售创作台·空镜对齐] 语义分段 anchor 晚于线性估时过多，采用线性 shotId={} anchor={} "
                                        + "segmentStart={}s linearAnchorStart={}s",
                                shotId, abbreviate(anchor), round2(seg.getStartSec()), round2(linearTimes[0]));
                        return new SegmentMatchResult(
                                computeSlot(scriptText, anchor, videoDurationSec, fps, shotId),
                                searchFromSegmentIdx);
                    }
                    Slot slot = slotFromAnchorTimes(anchor, seg.getStartSec(), seg.getEndSec(),
                            videoDurationSec, fps);
                    return new SegmentMatchResult(slot, i + 1);
                }
            }
        }
        log.warn("[销售创作台·空镜对齐] 语义分段未匹配 anchor，回退线性 fallback shotId={} anchor={}",
                shotId, abbreviate(anchor));
        if (StrUtil.isNotBlank(scriptText)) {
            return new SegmentMatchResult(computeSlot(scriptText, anchor, videoDurationSec, fps, shotId),
                    searchFromSegmentIdx);
        }
        return new SegmentMatchResult(defaultSlot(videoDurationSec, fps, anchor), searchFromSegmentIdx);
    }

    private static double[] computeLinearAnchorTimes(String scriptText, String anchor, double videoDurationSec) {
        if (StrUtil.isBlank(scriptText) || StrUtil.isBlank(anchor) || videoDurationSec <= 0) {
            return null;
        }
        int totalWeight = scriptWeight(scriptText);
        if (totalWeight <= 0) {
            return null;
        }
        int charStart = findAnchorCharStart(scriptText, anchor);
        if (charStart < 0) {
            return null;
        }
        int charEnd = findAnchorCharEnd(scriptText, charStart, anchor);
        double anchorStartSec = weightToSec(scriptWeight(scriptText.substring(0, charStart)), totalWeight, videoDurationSec);
        double anchorEndSec = weightToSec(scriptWeight(scriptText.substring(0, charEnd)), totalWeight, videoDurationSec);
        return new double[]{anchorStartSec, anchorEndSec};
    }

    private static Slot computeSlotFromWords(List<SalesBrollWordTimestamp> words, String anchor,
                                             String scriptText, double videoDurationSec, int fps, String shotId) {
        return computeSlotFromWordsOrdered(buildNormalizedTranscript(words), words, anchor, scriptText,
                videoDurationSec, fps, shotId, 0);
    }

    private static Slot computeSlotFromSegments(List<SalesBrollSpeechSegment> segments, String anchor,
                                                String scriptText, double videoDurationSec, int fps, String shotId) {
        return computeSlotFromSegmentsOrdered(segments, anchor, scriptText, videoDurationSec, fps, shotId, 0).slot();
    }

    private static Slot slotFromAnchorTimes(String anchor, double anchorStartSec, double anchorEndSec,
                                            double videoDurationSec, int fps) {
        return slotFromAnchorTimes(anchor, anchorStartSec, anchorEndSec, videoDurationSec, fps, null);
    }

    private static Slot slotFromAnchorTimes(String anchor, double anchorStartSec, double anchorEndSec,
                                            double videoDurationSec, int fps,
                                            List<SalesBrollWordTimestamp> words) {
        double anchorSpanSec = Math.max(0.08, anchorEndSec - anchorStartSec);
        double startSec;
        Double keywordStart = words != null
                ? findKeywordTriggeredStartSec(words, anchor, anchorStartSec, anchorEndSec)
                : null;
        if (keywordStart != null && keywordStart >= 0) {
            startSec = keywordStart;
        } else {
            int anchorLen = normalizeKey(anchor).length();
            double intrusionRatio = anchorLen <= ANCHOR_SHORT_CHAR_LEN
                    ? ANCHOR_INTRUSION_RATIO_SHORT
                    : ANCHOR_INTRUSION_RATIO_LONG;
            startSec = anchorStartSec + anchorSpanSec * intrusionRatio + TTS_VISUAL_LAG_SEC;
        }
        double rawIdealStartSec = startSec;
        startSec = clampInsertStartSec(startSec, videoDurationSec);
        double durationSec = brollDurationForAnchor(anchor);
        double endSec = Math.min(startSec + durationSec, videoDurationSec - 0.05);
        if (endSec <= startSec) {
            endSec = Math.min(startSec + 0.5, videoDurationSec);
        }
        Slot slot = toSlot(startSec, endSec, fps, anchor, rawIdealStartSec);
        slot.durationSec = durationSec;
        slot.idealStartSec = rawIdealStartSec;
        slot.anchorEndSec = anchorEndSec;
        return slot;
    }

    /** 在 anchor 时间范围内，按核心意象词触发切入（如 辛亥革命、战乱） */
    private static Double findKeywordTriggeredStartSec(List<SalesBrollWordTimestamp> words, String anchor,
                                                       double anchorStartSec, double anchorEndSec) {
        List<String> candidates = buildVisualKeywordCandidates(anchor);
        for (String kw : candidates) {
            WordMatch match = findSubstringInWords(words, kw);
            if (match == null) {
                continue;
            }
            double t = words.get(match.startIdx()).getStartSec();
            if (t >= anchorStartSec - 0.3 && t <= anchorEndSec + 0.5) {
                return t + KEYWORD_VISUAL_LAG_SEC;
            }
        }
        return null;
    }

    private static List<String> buildVisualKeywordCandidates(String anchor) {
        List<String> candidates = new ArrayList<>();
        String norm = normalizeKey(anchor);
        if (norm.isEmpty()) {
            return candidates;
        }
        String[] priority = {
                "辛亥革命", "战乱", "战争", "革命", "起义", "逃难", "破产", "倒闭", "查封",
                "押房", "卖理财", "商路", "资产", "公司", "家庭"
        };
        for (String kw : priority) {
            if (norm.contains(normalizeKey(kw))) {
                candidates.add(kw);
            }
        }
        for (int len = Math.min(8, norm.length()); len >= 3; len--) {
            for (int i = 0; i <= norm.length() - len; i++) {
                candidates.add(norm.substring(i, i + len));
            }
        }
        return candidates;
    }

    private static WordMatch findSubstringInWords(List<SalesBrollWordTimestamp> words, String substring) {
        String normSub = normalizeKey(substring);
        if (normSub.isEmpty()) {
            return null;
        }
        StringBuilder normBuilder = new StringBuilder();
        List<Integer> normToWordIdx = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            String normWord = normalizeKey(words.get(i).getText());
            for (int c = 0; c < normWord.length(); c++) {
                normBuilder.append(normWord.charAt(c));
                normToWordIdx.add(i);
            }
        }
        String normTranscript = normBuilder.toString();
        int idx = normTranscript.indexOf(normSub);
        if (idx < 0) {
            return null;
        }
        int endIdx = idx + normSub.length() - 1;
        if (endIdx >= normToWordIdx.size()) {
            endIdx = normToWordIdx.size() - 1;
        }
        return new WordMatch(normToWordIdx.get(idx), normToWordIdx.get(endIdx), endIdx);
    }

    private static WordMatch findAnchorInWordsFrom(NormalizedTranscript transcript, String anchor,
                                                   int fromNormCharIdx) {
        String normAnchor = normalizeKey(anchor);
        if (normAnchor.isEmpty()) {
            return null;
        }
        String normTranscript = transcript.normTranscript();
        List<Integer> normToWordIdx = transcript.normToWordIdx();
        int idx = normTranscript.indexOf(normAnchor, Math.max(0, fromNormCharIdx));
        int matchedLen = normAnchor.length();
        if (idx < 0 && normAnchor.length() > 8) {
            matchedLen = Math.min(12, normAnchor.length());
            idx = normTranscript.indexOf(normAnchor.substring(0, matchedLen), Math.max(0, fromNormCharIdx));
        }
        if (idx < 0) {
            return null;
        }
        int endIdx = idx + matchedLen - 1;
        if (endIdx >= normToWordIdx.size()) {
            endIdx = normToWordIdx.size() - 1;
        }
        return new WordMatch(normToWordIdx.get(idx), normToWordIdx.get(endIdx), endIdx);
    }

    private static WordMatch findAnchorInWords(List<SalesBrollWordTimestamp> words, String anchor) {
        return findAnchorInWordsFrom(buildNormalizedTranscript(words), anchor, 0);
    }

    private static void applyInternal(ObjectNode planRoot, String scriptText,
                                      double videoDurationSec, int fps, boolean syncSegments) {
        JsonNode shots = planRoot.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray) || shotArray.isEmpty()) {
            return;
        }
        List<Slot> slots = new ArrayList<>();
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            String anchor = shotObj.path("scriptAnchor").asText("");
            Slot slot = computeSlot(scriptText, anchor, videoDurationSec, fps,
                    shotObj.path("shotId").asText("broll"));
            slot.shotId = shotObj.path("shotId").asText("broll");
            slot.segmentIndex = shotObj.path("segmentIndex").asInt(-1);
            slots.add(slot);
        }
        slots.sort(Comparator.comparingInt(s -> shotIdOrderKeyFromString(s.shotId)));
        finalizeSlotTimeline(slots, scriptText, videoDurationSec, fps);

        java.util.Map<String, Slot> slotByShotId = new java.util.HashMap<>();
        for (Slot slot : slots) {
            if (StrUtil.isNotBlank(slot.shotId)) {
                slotByShotId.put(slot.shotId, slot);
            }
        }
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            String shotId = shotObj.path("shotId").asText("broll");
            Slot slot = slotByShotId.get(shotId);
            if (slot == null || slot.skipped) {
                continue;
            }
            shotObj.put("startSec", slot.startSec);
            shotObj.put("endSec", slot.endSec);
            shotObj.put("durationSec", Math.max(0.05, slot.endSec - slot.startSec));
            shotObj.put("insertStartFrame", slot.startFrame);
            shotObj.put("insertEndFrame", slot.endFrame);

            if (syncSegments && slot.segmentIndex > 0) {
                syncBrollSegment(planRoot, slot);
            }
            log.info("[销售创作台·空镜对齐] 规划 shotId={} anchor={} sec=[{}-{}] frames=[{}-{}]",
                    slot.shotId, abbreviate(slot.anchor), slot.startSec, slot.endSec,
                    slot.startFrame, slot.endFrame);
        }
    }

    private static int shotIdOrderKeyFromString(String shotId) {
        if (StrUtil.isBlank(shotId)) {
            return Integer.MAX_VALUE;
        }
        if (shotId.startsWith("broll-")) {
            try {
                return Integer.parseInt(shotId.substring("broll-".length()));
            } catch (NumberFormatException ignored) {
                return Integer.MAX_VALUE;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static void syncBrollSegment(ObjectNode planRoot, Slot slot) {
        JsonNode segments = planRoot.get("segments");
        if (!(segments instanceof ArrayNode segmentArray)) {
            return;
        }
        for (JsonNode seg : segmentArray) {
            if (!(seg instanceof ObjectNode segObj)) {
                continue;
            }
            if (segObj.path("segmentIndex").asInt(-1) != slot.segmentIndex) {
                continue;
            }
            if (!"broll".equals(segObj.path("type").asText())) {
                continue;
            }
            segObj.put("startSec", slot.startSec);
            segObj.put("endSec", slot.endSec);
            segObj.put("insertStartFrame", slot.startFrame);
            segObj.put("insertEndFrame", slot.endFrame);
            segObj.put("durationSec", Math.max(0.05, slot.endSec - slot.startSec));
            return;
        }
    }

    private static Slot computeSlot(String scriptText, String anchor, double videoDurationSec,
                                    int fps, String shotId) {
        int totalWeight = scriptWeight(scriptText);
        if (totalWeight <= 0 || videoDurationSec <= 0) {
            return defaultSlot(videoDurationSec, fps, anchor);
        }

        int charStart = findAnchorCharStart(scriptText, anchor);
        if (charStart >= 0) {
            int charEnd = findAnchorCharEnd(scriptText, charStart, anchor);
            int beforeStartWeight = scriptWeight(scriptText.substring(0, charStart));
            int beforeEndWeight = scriptWeight(scriptText.substring(0, charEnd));
            double anchorStartSec = weightToSec(beforeStartWeight, totalWeight, videoDurationSec);
            double anchorEndSec = weightToSec(beforeEndWeight, totalWeight, videoDurationSec);
            double anchorSpanSec = Math.max(0.08, anchorEndSec - anchorStartSec);
            int anchorLen = normalizeKey(anchor).length();
            double intrusionRatio = anchorLen <= ANCHOR_SHORT_CHAR_LEN
                    ? ANCHOR_INTRUSION_RATIO_SHORT
                    : ANCHOR_INTRUSION_RATIO_LONG;
            double rawIdealStartSec = anchorStartSec + anchorSpanSec * intrusionRatio + TTS_VISUAL_LAG_SEC;
            double startSec = clampInsertStartSec(rawIdealStartSec, videoDurationSec);
            double durationSec = brollDurationForAnchor(anchor);
            double endSec = Math.min(startSec + durationSec, videoDurationSec - 0.05);
            if (endSec <= startSec) {
                endSec = Math.min(startSec + 0.5, videoDurationSec);
            }
            Slot slot = toSlot(startSec, endSec, fps, anchor, rawIdealStartSec);
            slot.durationSec = durationSec;
            slot.idealStartSec = rawIdealStartSec;
            slot.anchorEndSec = anchorEndSec;
            return slot;
        }

        List<SentenceSpan> spans = splitScript(scriptText);
        int sentenceIdx = findSentenceIndex(spans, anchor);
        if (sentenceIdx < 0) {
            log.warn("[销售创作台·空镜对齐] 未匹配到 anchor，使用默认位置 shotId={} anchor={}",
                    shotId, abbreviate(anchor));
            return defaultSlot(videoDurationSec, fps, anchor);
        }

        int beforeWeight = spans.subList(0, sentenceIdx).stream().mapToInt(SentenceSpan::weight).sum();
        double sentenceStartSec = (beforeWeight / (double) totalWeight) * videoDurationSec;
        int sentenceWeight = spans.get(sentenceIdx).weight();
        double sentenceDur = (sentenceWeight / (double) totalWeight) * videoDurationSec;
        double sentenceEndSec = sentenceStartSec + sentenceDur;
        // 空镜在对应句口播进行中后段切入，并略滞后于线性字序，避免画面超前于口播
        double rawIdealStartSec = sentenceStartSec + sentenceDur * SENTENCE_INTRUSION_RATIO + TTS_VISUAL_LAG_SEC;
        double startSec = clampInsertStartSec(rawIdealStartSec, videoDurationSec);
        double durationSec = brollDurationForAnchor(anchor);
        double endSec = Math.min(startSec + durationSec, videoDurationSec - 0.05);
        if (endSec <= startSec) {
            endSec = Math.min(startSec + 0.5, videoDurationSec);
        }
        Slot slot = toSlot(startSec, endSec, fps, anchor, rawIdealStartSec);
        slot.durationSec = durationSec;
        slot.idealStartSec = rawIdealStartSec;
        slot.anchorEndSec = sentenceEndSec;
        return slot;
    }

    private static double computeMinStart(double videoDurationSec) {
        return Math.min(HOOK_TAIL_RESERVE_SEC, videoDurationSec * 0.08);
    }

    private static double computeSingleMaxStart(double videoDurationSec) {
        double tailReserve = Math.min(HOOK_TAIL_RESERVE_SEC, videoDurationSec * 0.08);
        return Math.max(computeMinStart(videoDurationSec),
                videoDurationSec - BROLL_DURATION_MAX_SEC - tailReserve);
    }

    /** 片尾多条空镜被 singleMax clamp 压在一起时，在尾窗内按序分配 */
    private static void distributeTailClampedSlots(List<Slot> slots, String scriptText,
                                                   double videoDurationSec, int fps) {
        double singleMaxStart = computeSingleMaxStart(videoDurationSec);
        List<Slot> tail = new ArrayList<>();
        for (Slot slot : slots) {
            if (slot.skipped) {
                continue;
            }
            if (slot.rawIdealStartSec >= singleMaxStart - 0.05
                    || Math.abs(slot.startSec - singleMaxStart) < 0.05) {
                tail.add(slot);
            }
        }
        if (tail.isEmpty()) {
            return;
        }
        tail.sort(Comparator.comparingDouble(s -> s.rawIdealStartSec));
        boolean needsDistribution = tail.size() > 1
                || tail.get(0).rawIdealStartSec > singleMaxStart + 0.01;
        if (!needsDistribution) {
            return;
        }
        int n = tail.size();
        for (Slot slot : tail) {
            if (slot.durationSec <= 0) {
                slot.durationSec = brollDurationForAnchor(slot.anchor);
            }
        }
        double windowEnd = videoDurationSec - tail.get(n - 1).durationSec - TAIL_SLOT_END_MARGIN_SEC;
        double totalSpan = 0;
        for (int i = 0; i < n; i++) {
            totalSpan += tail.get(i).durationSec;
            if (i < n - 1) {
                totalSpan += estimateMinClauseGapSec(scriptText, tail.get(i).anchor, tail.get(i + 1).anchor,
                        videoDurationSec);
            }
        }
        double windowStart = Math.max(computeMinStart(videoDurationSec),
                windowEnd - totalSpan + tail.get(0).durationSec);
        double cursor = windowStart;
        for (int i = 0; i < n; i++) {
            Slot slot = tail.get(i);
            double assigned = Math.min(cursor, windowEnd);
            double endSec = Math.min(assigned + slot.durationSec, videoDurationSec - 0.05);
            applyTimesToSlot(slot, assigned, endSec, fps);
            slot.idealStartSec = assigned;
            log.info("[销售创作台·空镜对齐] shotId={} 片尾分配 start={}s end={}s duration={}s",
                    slot.shotId, round2(assigned), round2(endSec), round2(slot.durationSec));
            if (i < n - 1) {
                cursor = endSec + estimateMinClauseGapSec(scriptText, slot.anchor, tail.get(i + 1).anchor,
                        videoDurationSec);
            }
        }
    }

    private static void rejectHardOverlappingSlots(List<Slot> slots) {
        List<Slot> active = slots.stream()
                .filter(s -> !s.skipped)
                .sorted(Comparator.comparingDouble(s -> s.startSec))
                .toList();
        for (int i = 1; i < active.size(); i++) {
            Slot prev = active.get(i - 1);
            Slot cur = active.get(i);
            double overlapSec = prev.endSec - cur.startSec;
            boolean sameStart = Math.abs(prev.startSec - cur.startSec) < 0.05
                    || prev.startFrame == cur.startFrame;
            if (sameStart || overlapSec > HARD_OVERLAP_SEC) {
                cur.skipped = true;
                log.warn("[销售创作台·空镜对齐] 因与同屏空镜重叠跳过 shotId={} anchor={} prevShotId={} sec=[{}-{}]",
                        cur.shotId, abbreviate(cur.anchor), prev.shotId,
                        round2(cur.startSec), round2(cur.endSec));
            }
        }
    }

    private static void applyTimesToSlot(Slot slot, double startSec, double endSec, int fps) {
        slot.startSec = Math.max(0, startSec);
        slot.endSec = Math.max(slot.startSec + 0.05, endSec);
        slot.startFrame = secToStartFrame(slot.startSec, fps);
        slot.endFrame = secToEndFrame(slot.endSec, fps);
    }

    /** 限制插入点：避开片头钩子与片尾 CTA，并保证能放下空镜时长 */
    private static double clampInsertStartSec(double startSec, double videoDurationSec) {
        double minStart = computeMinStart(videoDurationSec);
        double maxStart = computeSingleMaxStart(videoDurationSec);
        return Math.max(minStart, Math.min(startSec, maxStart));
    }

    private static Slot defaultSlot(double videoDurationSec, int fps, String anchor) {
        double rawIdealStartSec = videoDurationSec * 0.42;
        double startSec = clampInsertStartSec(rawIdealStartSec, videoDurationSec);
        return buildSlot(startSec, videoDurationSec, fps, anchor, rawIdealStartSec);
    }

    private static Slot buildSlot(double startSec, double videoDurationSec, int fps, String anchor) {
        return buildSlot(startSec, videoDurationSec, fps, anchor, startSec);
    }

    private static Slot buildSlot(double startSec, double videoDurationSec, int fps, String anchor,
                                  double rawIdealStartSec) {
        double durationSec = brollDurationForAnchor(anchor);
        double endSec = Math.min(startSec + durationSec, videoDurationSec - 0.05);
        if (endSec <= startSec) {
            endSec = Math.min(startSec + 0.5, videoDurationSec);
        }
        Slot slot = toSlot(startSec, endSec, fps, anchor, rawIdealStartSec);
        slot.durationSec = durationSec;
        return slot;
    }

    private static Slot toSlot(double startSec, double endSec, int fps, String anchor) {
        return toSlot(startSec, endSec, fps, anchor, startSec);
    }

    private static Slot toSlot(double startSec, double endSec, int fps, String anchor, double rawIdealStartSec) {
        Slot slot = new Slot();
        slot.anchor = anchor;
        slot.startSec = Math.max(0, startSec);
        slot.endSec = Math.max(slot.startSec + 0.05, endSec);
        slot.rawIdealStartSec = rawIdealStartSec;
        slot.idealStartSec = rawIdealStartSec;
        slot.anchorEndSec = slot.endSec;
        slot.durationSec = brollDurationForAnchor(anchor);
        slot.startFrame = secToStartFrame(slot.startSec, fps);
        slot.endFrame = secToEndFrame(slot.endSec, fps);
        return slot;
    }

    private static void resolveOverlaps(List<Slot> slots, String scriptText,
                                        double videoDurationSec, int fps) {
        for (Slot slot : slots) {
            if (slot.idealStartSec <= 0) {
                slot.idealStartSec = slot.startSec;
            }
            if (slot.durationSec <= 0) {
                slot.durationSec = brollDurationForAnchor(slot.anchor);
            }
        }
        slots.sort(Comparator.comparingDouble(s -> s.idealStartSec));
        for (int i = 1; i < slots.size(); i++) {
            Slot prev = slots.get(i - 1);
            Slot cur = slots.get(i);
            if (prev.skipped) {
                continue;
            }
            double minGapSec = estimateMinClauseGapSec(scriptText, prev.anchor, cur.anchor, videoDurationSec);
            double minStart = prev.endSec + minGapSec;
            if (cur.startSec >= minStart) {
                continue;
            }
            double idealStart = cur.idealStartSec;
            double pushedStart = clampInsertStartSec(minStart, videoDurationSec);
            double drift = pushedStart - idealStart;
            boolean tooLate = pushedStart > cur.anchorEndSec + LATE_AFTER_ANCHOR_SEC;
            boolean tooMuchDrift = drift > MAX_DRIFT_SEC;
            if (tooLate || tooMuchDrift) {
                cur.skipped = true;
                log.warn("[销售创作台·空镜对齐] 因最小间隔顶推后无法对齐，跳过 shotId={} anchor={} "
                                + "idealStart={}s pushedStart={}s anchorEnd={}s drift={}s minGap={}s",
                        cur.shotId, abbreviate(cur.anchor), round2(idealStart), round2(pushedStart),
                        round2(cur.anchorEndSec), round2(drift), round2(minGapSec));
                continue;
            }
            cur.startSec = pushedStart;
            cur.endSec = Math.min(cur.startSec + cur.durationSec, videoDurationSec - 0.05);
            if (cur.endSec <= cur.startSec) {
                cur.endSec = Math.min(cur.startSec + 0.5, videoDurationSec);
            }
            cur.startFrame = secToStartFrame(cur.startSec, fps);
            cur.endFrame = secToEndFrame(cur.endSec, fps);
            log.info("[销售创作台·空镜对齐] shotId={} 因最小间隔 minGap={}s 从 {}s 顶推至 {}s（漂移 {}s）",
                    cur.shotId, round2(minGapSec), round2(idealStart), round2(cur.startSec), round2(drift));
        }
    }

    private static int findSentenceIndex(List<SentenceSpan> spans, String anchor) {
        if (StrUtil.isBlank(anchor)) {
            return -1;
        }
        String normAnchor = normalizeKey(anchor);
        if (normAnchor.isEmpty()) {
            return -1;
        }
        int bestIdx = -1;
        int bestScore = 0;
        for (int i = 0; i < spans.size(); i++) {
            String normSentence = normalizeKey(spans.get(i).text());
            if (normSentence.isEmpty()) {
                continue;
            }
            if (normSentence.equals(normAnchor)) {
                return i;
            }
            if (normSentence.contains(normAnchor) || normAnchor.contains(normSentence)) {
                int score = Math.min(normSentence.length(), normAnchor.length());
                if (score > bestScore) {
                    bestScore = score;
                    bestIdx = i;
                }
            }
        }
        return bestIdx;
    }

    private static double weightToSec(int weight, int totalWeight, double videoDurationSec) {
        if (totalWeight <= 0 || videoDurationSec <= 0) {
            return 0;
        }
        return (weight / (double) totalWeight) * videoDurationSec;
    }

    /** anchor 在原文中的结束字符下标（不含），与 findAnchorCharStart 成对使用 */
    private static int findAnchorCharEnd(String scriptText, int charStart, String anchor) {
        if (charStart < 0 || StrUtil.isBlank(scriptText)) {
            return charStart;
        }
        String trimmed = anchor == null ? "" : anchor.trim();
        if (!trimmed.isEmpty() && charStart + trimmed.length() <= scriptText.length()) {
            String slice = scriptText.substring(charStart, charStart + trimmed.length());
            if (normalizeKey(slice).equals(normalizeKey(trimmed))
                    || slice.equals(trimmed)
                    || scriptText.startsWith(trimmed, charStart)) {
                return charStart + trimmed.length();
            }
        }
        int normLen = normalizeKey(anchor).length();
        if (normLen <= 0) {
            return Math.min(charStart + 1, scriptText.length());
        }
        int normPos = 0;
        int i = charStart;
        while (i < scriptText.length() && normPos < normLen) {
            if (!normalizeKey(String.valueOf(scriptText.charAt(i))).isEmpty()) {
                normPos++;
            }
            i++;
        }
        return Math.max(charStart + 1, Math.min(i, scriptText.length()));
    }

    private static int findAnchorCharStart(String scriptText, String anchor) {
        String normScript = normalizeKey(scriptText);
        String normAnchor = normalizeKey(anchor);
        if (normAnchor.isEmpty()) {
            return -1;
        }
        int idx = normScript.indexOf(normAnchor);
        if (idx >= 0) {
            return mapNormalizedIndexToOriginal(scriptText, idx);
        }
        if (normAnchor.length() > 8) {
            String partial = normAnchor.substring(0, Math.min(12, normAnchor.length()));
            idx = normScript.indexOf(partial);
            if (idx >= 0) {
                return mapNormalizedIndexToOriginal(scriptText, idx);
            }
        }
        return -1;
    }

    private static int mapNormalizedIndexToOriginal(String scriptText, int normalizedIndex) {
        int normPos = 0;
        for (int i = 0; i < scriptText.length(); i++) {
            if (!normalizeKey(String.valueOf(scriptText.charAt(i))).isEmpty()) {
                if (normPos == normalizedIndex) {
                    return i;
                }
                normPos++;
            }
        }
        return Math.min(normalizedIndex, scriptText.length() - 1);
    }

    private static List<SentenceSpan> splitScript(String scriptText) {
        List<SentenceSpan> spans = new ArrayList<>();
        String[] parts = SENTENCE_SPLIT.split(scriptText.trim());
        int charCursor = 0;
        for (String part : parts) {
            String sentence = part.trim();
            if (sentence.isEmpty()) {
                continue;
            }
            int idx = scriptText.indexOf(sentence, charCursor);
            if (idx < 0) {
                idx = charCursor;
            }
            spans.add(new SentenceSpan(sentence, idx));
            charCursor = idx + sentence.length();
        }
        if (spans.isEmpty() && StrUtil.isNotBlank(scriptText)) {
            spans.add(new SentenceSpan(scriptText.trim(), 0));
        }
        return spans;
    }

    private static int scriptWeight(String scriptText) {
        if (StrUtil.isBlank(scriptText)) {
            return 0;
        }
        return normalizeKey(scriptText).length();
    }

    private static String normalizeKey(String text) {
        if (text == null) {
            return "";
        }
        return PUNCT.matcher(text).replaceAll("");
    }

    private static int secToStartFrame(double startSec, int fps) {
        return Math.max(0, (int) Math.round(startSec * fps));
    }

    private static int secToEndFrame(double endSec, int fps) {
        return Math.max(0, (int) Math.round(endSec * fps) - 1);
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() <= 40 ? s : s.substring(0, 40) + "...";
    }

    private record SentenceSpan(String text, int charStart) {
        int weight() {
            return normalizeKey(text).length();
        }
    }

    private static final class Slot {
        String shotId;
        String anchor;
        int segmentIndex;
        double rawIdealStartSec;
        double idealStartSec;
        double anchorEndSec;
        double startSec;
        double endSec;
        double durationSec;
        int startFrame;
        int endFrame;
        int matchEndNormIdx = -1;
        boolean skipped;
    }
}
