package com.lingying.digitalhuman.web.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.web.dto.SalesBrollComposeInsert;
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

    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[。！？!?\\n]+");
    private static final Pattern PUNCT = Pattern.compile("[，。！？、；：'\"（）\\[\\]【】\\s]+");
    private static final double DEFAULT_CHARS_PER_SEC = 3.6;
    /** 单条空镜固定时长（秒） */
    public static final double BROLL_DURATION_SEC = 4.0;
    /** 相邻空镜最小间隔（秒） */
    private static final double MIN_GAP_SEC = 4.0;
    /** 片头/片尾保留 talking_head 的时长（秒） */
    private static final double HOOK_TAIL_RESERVE_SEC = 2.5;
    /**
     * 口播相对「纯字数线性映射」略慢，用于规划阶段时长估算（合成阶段会用真实成片时长重算）。
     */
    private static final double SPEECH_PACE_BIAS = 1.08;
    /**
     * 在 scriptAnchor 片段内的切入比例：短 anchor 略靠前，长句靠中后段，避免空镜早于口播意象。
     */
    private static final double ANCHOR_INTRUSION_RATIO_SHORT = 0.38;
    private static final double ANCHOR_INTRUSION_RATIO_LONG = 0.52;
    private static final int ANCHOR_SHORT_CHAR_LEN = 12;
    /** 合成观感上画面略滞后于 TTS 起音，用于与口播听感对齐（秒） */
    private static final double TTS_VISUAL_LAG_SEC = 0.22;
    /** 句级 fallback：在整句口播进度中的切入比例 */
    private static final double SENTENCE_INTRUSION_RATIO = 0.48;

    private SalesBrollTimelineAligner() {
    }

    /** 单条空镜展示与 Seedance 生成时长（秒），固定 4 秒。 */
    public static double brollDurationForSpeechSegment(double speechSegmentSec) {
        return BROLL_DURATION_SEC;
    }

    public static double estimateDurationSec(String scriptText) {
        int weight = scriptWeight(scriptText);
        if (weight <= 0) {
            return 10.0;
        }
        return Math.max(6.0, (weight / DEFAULT_CHARS_PER_SEC) * SPEECH_PACE_BIAS);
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

    /** 合成前：按口播成片真实时长，重算 insert 帧区间 */
    public static void applyToInserts(List<SalesBrollComposeInsert> inserts, String scriptText,
                                      double videoDurationSec, int fps) {
        if (inserts == null || inserts.isEmpty() || StrUtil.isBlank(scriptText) || videoDurationSec <= 0) {
            return;
        }
        List<Slot> slots = new ArrayList<>();
        for (SalesBrollComposeInsert insert : inserts) {
            String anchor = StrUtil.blankToDefault(insert.getScriptAnchor(), "");
            Slot slot = computeSlot(scriptText, anchor, videoDurationSec, fps, insert.getShotId());
            slot.shotId = insert.getShotId();
            slots.add(slot);
        }
        resolveOverlaps(slots, videoDurationSec, fps);
        for (int i = 0; i < inserts.size(); i++) {
            Slot slot = slots.get(i);
            inserts.get(i).setInsertStartFrame(slot.startFrame);
            inserts.get(i).setInsertEndFrame(slot.endFrame);
            log.info("[销售创作台·空镜对齐] shotId={} anchor={} sec=[{}-{}] frames=[{}-{}] videoDur={}s",
                    slot.shotId, abbreviate(slot.anchor), slot.startSec, slot.endSec,
                    slot.startFrame, slot.endFrame, videoDurationSec);
        }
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

            shotObj.put("startSec", slot.startSec);
            shotObj.put("endSec", slot.endSec);
            shotObj.put("durationSec", Math.max(0.05, slot.endSec - slot.startSec));
            shotObj.put("insertStartFrame", slot.startFrame);
            shotObj.put("insertEndFrame", slot.endFrame);
        }
        resolveOverlaps(slots, videoDurationSec, fps);

        for (int i = 0; i < shotArray.size() && i < slots.size(); i++) {
            if (!(shotArray.get(i) instanceof ObjectNode shotObj)) {
                continue;
            }
            Slot slot = slots.get(i);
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
            double startSec = anchorStartSec + anchorSpanSec * intrusionRatio + TTS_VISUAL_LAG_SEC;
            startSec = clampInsertStartSec(startSec, videoDurationSec);
            double endSec = Math.min(startSec + BROLL_DURATION_SEC, videoDurationSec - 0.05);
            if (endSec <= startSec) {
                endSec = Math.min(startSec + 0.5, videoDurationSec);
            }
            return toSlot(startSec, endSec, fps, anchor);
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
        // 空镜在对应句口播进行中后段切入，并略滞后于线性字序，避免画面超前于口播
        double startSec = sentenceStartSec + sentenceDur * SENTENCE_INTRUSION_RATIO + TTS_VISUAL_LAG_SEC;
        startSec = clampInsertStartSec(startSec, videoDurationSec);
        double endSec = Math.min(startSec + BROLL_DURATION_SEC, videoDurationSec - 0.05);
        if (endSec <= startSec) {
            endSec = Math.min(startSec + 0.5, videoDurationSec);
        }
        return toSlot(startSec, endSec, fps, anchor);
    }

    /** 限制插入点：避开片头钩子与片尾 CTA，并保证能放下空镜时长 */
    private static double clampInsertStartSec(double startSec, double videoDurationSec) {
        double headReserve = Math.min(HOOK_TAIL_RESERVE_SEC, videoDurationSec * 0.08);
        double tailReserve = Math.min(HOOK_TAIL_RESERVE_SEC, videoDurationSec * 0.08);
        double minStart = headReserve;
        double maxStart = Math.max(minStart, videoDurationSec - BROLL_DURATION_SEC - tailReserve);
        return Math.max(minStart, Math.min(startSec, maxStart));
    }

    private static Slot defaultSlot(double videoDurationSec, int fps, String anchor) {
        double startSec = clampInsertStartSec(videoDurationSec * 0.42, videoDurationSec);
        return buildSlot(startSec, videoDurationSec, fps, anchor);
    }

    private static Slot buildSlot(double startSec, double videoDurationSec, int fps, String anchor) {
        double endSec = Math.min(startSec + BROLL_DURATION_SEC, videoDurationSec - 0.05);
        if (endSec <= startSec) {
            endSec = Math.min(startSec + 0.5, videoDurationSec);
        }
        return toSlot(startSec, endSec, fps, anchor);
    }

    private static Slot toSlot(double startSec, double endSec, int fps, String anchor) {
        Slot slot = new Slot();
        slot.anchor = anchor;
        slot.startSec = Math.max(0, startSec);
        slot.endSec = Math.max(slot.startSec + 0.05, endSec);
        slot.startFrame = secToStartFrame(slot.startSec, fps);
        slot.endFrame = secToEndFrame(slot.endSec, fps);
        return slot;
    }

    private static void resolveOverlaps(List<Slot> slots, double videoDurationSec, int fps) {
        slots.sort(Comparator.comparingDouble(s -> s.startSec));
        for (int i = 1; i < slots.size(); i++) {
            Slot prev = slots.get(i - 1);
            Slot cur = slots.get(i);
            double minStart = prev.endSec + MIN_GAP_SEC;
            if (cur.startSec < minStart) {
                cur.startSec = clampInsertStartSec(minStart, videoDurationSec);
                cur.endSec = Math.min(cur.startSec + BROLL_DURATION_SEC, videoDurationSec - 0.05);
                if (cur.endSec <= cur.startSec) {
                    cur.endSec = Math.min(cur.startSec + 0.5, videoDurationSec);
                }
                cur.startFrame = secToStartFrame(cur.startSec, fps);
                cur.endFrame = secToEndFrame(cur.endSec, fps);
            }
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
        double startSec;
        double endSec;
        int startFrame;
        int endFrame;
    }
}
