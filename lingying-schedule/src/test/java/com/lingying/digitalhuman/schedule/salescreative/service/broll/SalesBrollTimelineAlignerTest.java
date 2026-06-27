package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeInsert;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollWordTimestamp;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SalesBrollTimelineAlignerTest {

    private static final double VIDEO_SEC = 60.68;
    private static final int FPS = 30;

    @Test
    void monotonicSearch_findsLaterOccurrenceAfterPreviousAnchor() {
        String script = repeat("甲", 20)
                + "第一次耶鲁大学"
                + repeat("乙", 30)
                + "晚年全靠耶鲁大学给他发生活补贴过日子"
                + repeat("丙", 20);
        String firstYale = "第一次耶鲁大学";
        String secondYale = "晚年全靠耶鲁大学给他发生活补贴过日子";

        List<SalesBrollWordTimestamp> words = new ArrayList<>();
        appendPhrase(words, firstYale, 8.0, 0.35);
        appendPhrase(words, secondYale, 22.0, 0.35);

        List<SalesBrollComposeInsert> inserts = new ArrayList<>(List.of(
                insert("broll-1", firstYale),
                insert("broll-2", secondYale)));

        SalesBrollTimelineAligner.applyToInsertsWithWords(inserts, script, words, VIDEO_SEC, FPS);

        assertEquals(2, inserts.size());
        double broll2Start = inserts.get(1).getInsertStartFrame() / (double) FPS;
        assertTrue(broll2Start >= 20.0 && broll2Start <= 26.0,
                "broll-2 should align near 22s monotonic match, got " + broll2Start);
    }

    @Test
    void crossValidation_prefersLinearWhenWordTimestampDeviates() {
        String prefix = repeat("甲", 40);
        String anchor = "晚年全靠耶鲁大学给他发生活补贴过日子";
        String suffix = repeat("乙", 80);
        String script = prefix + anchor + suffix;

        List<SalesBrollWordTimestamp> words = new ArrayList<>();
        appendPhrase(words, script, 0.0, 0.28);

        int yaleIdx = normalize(script).indexOf(normalize(anchor));
        int wordStart = mapNormIdxToWordIdx(words, yaleIdx);
        for (int i = wordStart; i < wordStart + normalize(anchor).length() && i < words.size(); i++) {
            SalesBrollWordTimestamp w = words.get(i);
            w.setStartSec(w.getStartSec() + 14.0);
            w.setEndSec(w.getEndSec() + 14.0);
        }

        List<SalesBrollComposeInsert> inserts = new ArrayList<>(List.of(insert("broll-2", anchor)));
        SalesBrollTimelineAligner.applyToInsertsWithWords(inserts, script, words, VIDEO_SEC, FPS);

        assertEquals(1, inserts.size());
        double startSec = inserts.get(0).getInsertStartFrame() / (double) FPS;
        assertTrue(startSec >= 18.0 && startSec <= 28.0,
                "word timestamps deviate >5s from linear, expect ~20-24s, got " + startSec);
        assertTrue(startSec < 30.0, "should not keep erroneous ~34s word alignment");
    }

    @Test
    void tailDistribution_spreadsTwoTailSlotsWithoutOverlap() {
        String script = repeat("甲", 120)
                + "把钱全砸在股票基金这些高波动产品里"
                + repeat("乙", 5)
                + "每个月都有一笔钱准时打到你账户上"
                + repeat("丙", 5);

        List<SalesBrollComposeInsert> inserts = new ArrayList<>(List.of(
                insert("broll-3", "把钱全砸在股票基金这些高波动产品里"),
                insert("broll-5", "每个月都有一笔钱准时打到你账户上")));

        SalesBrollTimelineAligner.applyToInserts(inserts, script, VIDEO_SEC, FPS);

        assertEquals(2, inserts.size());
        double start3 = inserts.get(0).getInsertStartFrame() / (double) FPS;
        double end3 = inserts.get(0).getInsertEndFrame() / (double) FPS;
        double start5 = inserts.get(1).getInsertStartFrame() / (double) FPS;
        assertTrue(start5 - end3 >= 2.0,
                "tail slots should be separated by at least 2s talking head gap, got delta="
                        + (start5 - end3));
    }

    @Test
    void planBrollShotCount_targetsConservativeBrollRatio() {
        String shortScript = repeat("甲", 30);
        SalesBrollTimelineAligner.BrollShotCountPlan shortPlan =
                SalesBrollTimelineAligner.planBrollShotCount(shortScript);
        assertTrue(shortPlan.estimatedVideoSec() >= 6.0);
        assertEquals(shortPlan.estimatedVideoSec() * SalesBrollTimelineAligner.BROLL_TARGET_RATIO,
                shortPlan.targetBrollTotalSec(), 0.01);
        assertTrue(shortPlan.recommendedShotCount() >= 1);

        String mediumScript = repeat("乙", 120);
        SalesBrollTimelineAligner.BrollShotCountPlan mediumPlan =
                SalesBrollTimelineAligner.planBrollShotCount(mediumScript);
        int uncappedByRatio = (int) Math.round(
                mediumPlan.targetBrollTotalSec() / SalesBrollTimelineAligner.BROLL_AVG_DURATION_SEC);
        assertTrue(mediumPlan.recommendedShotCount() <= mediumPlan.maxFitOnTimeline());
        int maxFitWithScript = SalesBrollTimelineAligner.maxShotsFitOnTimeline(mediumScript,
                mediumPlan.estimatedVideoSec());
        assertEquals(mediumPlan.maxFitOnTimeline(), maxFitWithScript);
        if (mediumPlan.recommendedShotCount() >= uncappedByRatio - 1) {
            double expectedBrollSec = mediumPlan.recommendedShotCount()
                    * SalesBrollTimelineAligner.BROLL_AVG_DURATION_SEC;
            double ratio = expectedBrollSec / mediumPlan.estimatedVideoSec();
            assertTrue(ratio >= 0.25 && ratio <= 0.45,
                    "uncapped plan should target ~35% b-roll, got ratio=" + ratio);
        } else {
            assertEquals(mediumPlan.maxFitOnTimeline(), mediumPlan.recommendedShotCount(),
                    "when timeline is tight, use max fit count");
        }
    }

    @Test
    void maxShotsFitOnTimeline_respectsHookTailAndMinGap() {
        int max60 = SalesBrollTimelineAligner.maxShotsFitOnTimeline("ignored", 60.0);
        assertTrue(max60 >= 5 && max60 <= 13, "60s video should fit roughly 5-13 shots, got " + max60);
    }

    @Test
    void estimateMinClauseGapSec_isFixedTwoSeconds() {
        assertEquals(2.0, SalesBrollTimelineAligner.estimateMinClauseGapSec(
                "甲句，乙句", "甲句", "乙句", 60.0), 0.01);
    }

    @Test
    void maxShotsFitOnTimeline_67sVideoAboutFourteenShots() {
        int max67 = SalesBrollTimelineAligner.maxShotsFitOnTimeline(null, 67.0);
        assertTrue(max67 >= 10 && max67 <= 15, "67s should fit ~14 shots, got " + max67);
    }

    @Test
    void estimatePlanningInsertStartSec_respectsHookReserve() {
        String script = "清代江南的苏绣匠人，订单排到半年后，" + repeat("甲", 80);
        double videoSec = SalesBrollTimelineAligner.estimateDurationSec(script);
        double opening = SalesBrollTimelineAligner.estimatePlanningInsertStartSec(
                script, "清代江南的苏绣匠人", videoSec);
        double later = SalesBrollTimelineAligner.estimatePlanningInsertStartSec(
                script, "订单排到半年后", videoSec);
        assertTrue(opening >= SalesBrollTimelineAligner.hookReserveSec(videoSec) - 0.01);
        assertTrue(SalesBrollTimelineAligner.isHookZoneAnchor(script, "清代江南的苏绣匠人", videoSec));
        assertTrue(later > opening || !SalesBrollTimelineAligner.isHookZoneAnchor(script, "订单排到半年后", videoSec));
    }

    @Test
    void brollDurationForAnchor_shortAnchorTwoSeconds_longAnchorThreeSeconds() {
        assertEquals(2.0, SalesBrollTimelineAligner.brollDurationForAnchor("股票套牢"));
        assertEquals(3.0, SalesBrollTimelineAligner.brollDurationForAnchor("攒的法币贬值到连一盒火柴都买不起"));
        assertEquals(2, SalesBrollTimelineAligner.brollDurationSecondsForAnchor("只要活着就能按月领钱"));
    }

    @Test
    void distributeTailClampedSlots_placesLastBrollNearVideoEnd() {
        String script = repeat("甲", 160)
                + "每个月都有一笔钱准时打到你账户上";

        List<SalesBrollComposeInsert> inserts = new ArrayList<>(List.of(
                insert("broll-5", "每个月都有一笔钱准时打到你账户上")));

        SalesBrollTimelineAligner.applyToInserts(inserts, script, VIDEO_SEC, FPS);

        assertEquals(1, inserts.size());
        double startSec = inserts.get(0).getInsertStartFrame() / (double) FPS;
        assertTrue(startSec >= 55.0,
                "tail slot should be placed near end (>=55s), got " + startSec);
    }

    private static SalesBrollComposeInsert insert(String shotId, String anchor) {
        SalesBrollComposeInsert insert = new SalesBrollComposeInsert();
        insert.setShotId(shotId);
        insert.setScriptAnchor(anchor);
        insert.setBrollVideoUrl("https://example.com/" + shotId + ".mp4");
        insert.setInsertStartFrame(0);
        insert.setInsertEndFrame(120);
        return insert;
    }

    private static void appendPhrase(List<SalesBrollWordTimestamp> words, String phrase, double startSec, double step) {
        double t = startSec;
        for (int i = 0; i < phrase.length(); i++) {
            char c = phrase.charAt(i);
            if (Character.isWhitespace(c)) {
                continue;
            }
            SalesBrollWordTimestamp w = new SalesBrollWordTimestamp();
            w.setText(String.valueOf(c));
            w.setStartSec(t);
            w.setEndSec(t + step);
            words.add(w);
            t += step;
        }
    }

    private static String repeat(String s, int n) {
        return s.repeat(n);
    }

    private static String normalize(String text) {
        return text.replaceAll("[，。！？、；：'\"（）\\[\\]【】\\s]+", "");
    }

    private static int mapNormIdxToWordIdx(List<SalesBrollWordTimestamp> words, int normIdx) {
        int normPos = 0;
        for (int i = 0; i < words.size(); i++) {
            String norm = normalize(words.get(i).getText());
            for (int c = 0; c < norm.length(); c++) {
                if (normPos == normIdx) {
                    return i;
                }
                normPos++;
            }
        }
        return Math.min(normIdx, words.size() - 1);
    }
}
