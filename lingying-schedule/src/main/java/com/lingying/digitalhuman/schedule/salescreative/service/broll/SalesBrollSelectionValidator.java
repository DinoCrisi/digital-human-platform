package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 空镜选段后校验：相邻空镜成片时间轴最小间隔、visualIntent 与 anchor 语义绑定。
 */
@Slf4j
public final class SalesBrollSelectionValidator {

    /** 口播分句/分镜单元边界（兜底选句共用） */
    public static final String SCRIPT_CLAUSE_DELIMITER_REGEX = "[。！？!?\\n\\r，,；;]+";

    /** @deprecated 规划阶段已改用成片时间轴最小间隔 {@link SalesBrollTimelineAligner#MIN_BROLL_GAP_SEC} */
    @Deprecated
    public static final int MIN_CLAUSE_GAP = 2;

    /** 规划选句：相邻 anchor 在口播分句序号上至少间隔（避免连续分句各选一条） */
    public static final int MIN_PLANNING_CLAUSE_INDEX_GAP = 3;

    private static final Pattern PUNCT = Pattern.compile("[，。！？、；：'\"（）\\[\\]【】\\s]+");

    private SalesBrollSelectionValidator() {
    }

    /**
     * 规划阶段时间轴密度预检：相邻空镜在估算成片上须间隔至少 {@link SalesBrollTimelineAligner#MIN_BROLL_GAP_SEC} 秒，
     * 插入起点含片头保留 clamp，且口播分句序号至少相隔 {@link #MIN_PLANNING_CLAUSE_INDEX_GAP}。
     * 按 scoreShot 贪心保留高分条目，再按原文顺序重排 shotId。
     */
    public static ArrayNode filterTooCloseAnchors(ArrayNode shots, String scriptText) {
        return filterPlanningAnchors(shots, scriptText,
                SalesBrollTimelineAligner.estimateDurationSec(scriptText));
    }

    public static ArrayNode filterPlanningAnchors(ArrayNode shots, String scriptText) {
        return filterPlanningAnchors(shots, scriptText,
                SalesBrollTimelineAligner.estimateDurationSec(scriptText));
    }

    public static ArrayNode filterPlanningAnchors(ArrayNode shots, String scriptText, double videoDurationSec) {
        if (shots == null || shots.isEmpty()) {
            return shots;
        }
        ArrayNode withoutHook = filterHookZoneAnchors(shots, scriptText, videoDurationSec);
        return filterTooCloseAnchors(withoutHook, scriptText, videoDurationSec);
    }

    /**
     * 剔除片头钩子区 anchor（口播起点早于 {@link SalesBrollTimelineAligner#hookReserveSec}）及首个分句。
     */
    public static ArrayNode filterHookZoneAnchors(ArrayNode shots, String scriptText, double videoDurationSec) {
        if (shots == null || shots.isEmpty() || StrUtil.isBlank(scriptText) || videoDurationSec <= 0) {
            return shots;
        }
        ArrayNode result = shots.arrayNode();
        int dropped = 0;
        for (int i = 0; i < shots.size(); i++) {
            if (!(shots.get(i) instanceof ObjectNode shotObj)) {
                continue;
            }
            String anchor = shotObj.path("scriptAnchor").asText("").trim();
            if (StrUtil.isBlank(anchor)) {
                result.add(shotObj);
                continue;
            }
            int charStart = findAnchorCharStart(scriptText, anchor);
            int clauseIdx = clauseIndexAtChar(scriptText, charStart);
            if (clauseIdx <= 0) {
                log.warn("[销售创作台·空镜选段] 片头分句不宜做空镜，丢弃 shotId={} anchor={}",
                        shotObj.path("shotId").asText("?"), abbreviate(anchor));
                dropped++;
                continue;
            }
            if (SalesBrollTimelineAligner.isHookZoneAnchor(scriptText, anchor, videoDurationSec)) {
                log.warn("[销售创作台·空镜选段] 片头钩子区（前 {}s）不宜做空镜，丢弃 shotId={} anchor={}",
                        String.format("%.1f", SalesBrollTimelineAligner.hookReserveSec(videoDurationSec)),
                        shotObj.path("shotId").asText("?"), abbreviate(anchor));
                dropped++;
                continue;
            }
            result.add(shotObj);
        }
        if (dropped > 0) {
            log.info("[销售创作台·空镜选段] 片头过滤 {} -> {} 条", shots.size(), result.size());
            for (int i = 0; i < result.size(); i++) {
                if (result.get(i) instanceof ObjectNode shotObj) {
                    shotObj.put("shotId", "broll-" + (i + 1));
                }
            }
        }
        return result;
    }

    public static ArrayNode filterTooCloseAnchors(ArrayNode shots, String scriptText, double videoDurationSec) {
        if (shots == null || shots.isEmpty() || StrUtil.isBlank(scriptText) || videoDurationSec <= 0) {
            return shots;
        }
        List<ShotCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < shots.size(); i++) {
            if (!(shots.get(i) instanceof ObjectNode shotObj)) {
                continue;
            }
            String anchor = shotObj.path("scriptAnchor").asText("").trim();
            if (StrUtil.isBlank(anchor)) {
                continue;
            }
            int charStart = findAnchorCharStart(scriptText, anchor);
            int clauseIdx = clauseIndexAtChar(scriptText, charStart);
            double startSec = SalesBrollTimelineAligner.estimatePlanningInsertStartSec(
                    scriptText, anchor, videoDurationSec);
            double durationSec = SalesBrollTimelineAligner.brollDurationForAnchor(anchor);
            candidates.add(new ShotCandidate(shotObj, charStart, clauseIdx, anchor, startSec, startSec + durationSec));
        }
        if (candidates.isEmpty()) {
            return shots;
        }

        candidates.sort((a, b) -> Integer.compare(scoreShot(b.shotObj), scoreShot(a.shotObj)));
        List<ShotCandidate> kept = new ArrayList<>();
        for (ShotCandidate candidate : candidates) {
            ShotCandidate conflict = null;
            for (ShotCandidate existing : kept) {
                if (planningSlotsTooClose(existing, candidate, scriptText)) {
                    conflict = existing;
                    break;
                }
            }
            if (conflict != null) {
                log.warn("[销售创作台·空镜选段] 选句过近（时间轴最小间隔 {}s，分句序号至少隔 {}），丢弃 shotId={} anchor={} start={}s（与 shotId={} 冲突）",
                        SalesBrollTimelineAligner.MIN_BROLL_GAP_SEC,
                        MIN_PLANNING_CLAUSE_INDEX_GAP,
                        candidate.shotObj.path("shotId").asText("?"), abbreviate(candidate.anchor),
                        String.format("%.1f", candidate.startSec),
                        conflict.shotObj.path("shotId").asText("?"));
                continue;
            }
            kept.add(candidate);
        }

        kept.sort(Comparator.comparingInt(c -> c.charStart < 0 ? Integer.MAX_VALUE : c.charStart));

        ArrayNode result = shots.arrayNode();
        for (int i = 0; i < kept.size(); i++) {
            ObjectNode shot = kept.get(i).shotObj;
            shot.put("shotId", "broll-" + (i + 1));
            result.add(shot);
        }
        if (result.size() < candidates.size()) {
            log.info("[销售创作台·空镜选段] 时间轴密度预检 {} -> {} 条", candidates.size(), result.size());
        }
        return result;
    }

    private static boolean planningSlotsTooClose(ShotCandidate a, ShotCandidate b, String scriptText) {
        if (a.clauseIdx >= 0 && b.clauseIdx >= 0
                && Math.abs(a.clauseIdx - b.clauseIdx) < MIN_PLANNING_CLAUSE_INDEX_GAP) {
            return true;
        }
        return timelineTooClose(a.startSec, a.endSec, b.startSec, b.endSec);
    }

    private static boolean timelineTooClose(double start1, double end1, double start2, double end2) {
        double gap = SalesBrollTimelineAligner.MIN_BROLL_GAP_SEC;
        return end1 + gap > start2 && end2 + gap > start1;
    }

    /**
     * 规划条数超过目标时，按 scoreShot 保留高分条目，再按原文顺序重排 shotId。
     */
    public static ArrayNode trimShotsToTargetCount(ArrayNode shots, int targetCount, String scriptText) {
        if (shots == null || targetCount <= 0 || shots.size() <= targetCount) {
            return shots;
        }
        List<ObjectNode> list = new ArrayList<>();
        for (int i = 0; i < shots.size(); i++) {
            if (shots.get(i) instanceof ObjectNode shotObj) {
                list.add(shotObj);
            }
        }
        if (list.size() <= targetCount) {
            return shots;
        }
        list.sort((a, b) -> Integer.compare(scoreShot(b), scoreShot(a)));
        List<ObjectNode> kept = new ArrayList<>(list.subList(0, targetCount));
        kept.sort(Comparator.comparingInt(o -> {
            int pos = findAnchorCharStart(scriptText, o.path("scriptAnchor").asText(""));
            return pos < 0 ? Integer.MAX_VALUE : pos;
        }));
        ArrayNode result = shots.arrayNode();
        for (int i = 0; i < kept.size(); i++) {
            ObjectNode shot = kept.get(i);
            shot.put("shotId", "broll-" + (i + 1));
            result.add(shot);
        }
        log.warn("[销售创作台·空镜选段] 规划 {} 条超过目标 {} 条，已按 scoreShot 截断", shots.size(), targetCount);
        return result;
    }

    /** visualIntent 是否与 anchor 有足够字面语义绑定（含反隐喻）。 */
    public static boolean visualIntentMatchesAnchor(String anchor, String visualIntent) {
        return SalesBrollVisualIntentRefiner.hasAdequateLiteralBinding(anchor, visualIntent);
    }

    /** anchor 与 visualIntent 偏差时规则修补（委托 {@link SalesBrollVisualIntentRefiner}）。 */
    public static String repairVisualIntentIfNeeded(String anchor, String visualIntent) {
        return SalesBrollVisualIntentRefiner.normalizeAndRepair(anchor, visualIntent, null);
    }

    public static String repairVisualIntentIfNeeded(String anchor, String visualIntent, ObjectNode shot) {
        return SalesBrollVisualIntentRefiner.normalizeAndRepair(anchor, visualIntent, shot);
    }

    public static int scoreShot(ObjectNode shot) {
        String anchor = shot.path("scriptAnchor").asText("");
        String visual = shot.path("visualIntent").asText("");
        String reason = shot.path("selectionReason").asText("");
        int score = Math.min(normalizeKey(anchor).length(), 50);
        score += SalesBrollVideoPromptRefiner.extractConcreteTokens(anchor, visual).size() * 8;
        score += Math.min(reason.length(), 80) / 4;
        if (visualIntentMatchesAnchor(anchor, visual)) {
            score += 25;
        } else {
            score -= 25;
        }
        if (SalesBrollVisualIntentRefiner.isWeakIntent(anchor, visual)) {
            score -= 15;
        }
        if (SalesBrollVisualIntentRefiner.isMetaphorOnly(anchor, visual)) {
            score -= 30;
        }
        return score;
    }

    /** 根据 anchor 在原文中的起始字符位置，定位其所属口播分句序号（从 0 起，边界：，。；？！及换行）。 */
    public static int clauseIndexAtChar(String scriptText, int charStart) {
        if (charStart < 0 || charStart >= scriptText.length()) {
            return -1;
        }
        int clauseIdx = 0;
        int clauseStart = 0;
        for (int pos = 0; pos < scriptText.length(); pos++) {
            char ch = scriptText.charAt(pos);
            if (!isClauseDelimiter(ch)) {
                continue;
            }
            if (charStart >= clauseStart && charStart < pos) {
                return clauseIdx;
            }
            clauseStart = pos + 1;
            clauseIdx++;
        }
        if (charStart >= clauseStart) {
            return clauseIdx;
        }
        return -1;
    }

    private static boolean isClauseDelimiter(char ch) {
        return ch == '。' || ch == '！' || ch == '？' || ch == '!' || ch == '?'
                || ch == '\n' || ch == '\r' || ch == '，' || ch == ','
                || ch == '；' || ch == ';';
    }

    public static int findAnchorCharStart(String scriptText, String anchor) {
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
        return Math.min(normalizedIndex, Math.max(0, scriptText.length() - 1));
    }

    private static String normalizeKey(String text) {
        if (text == null) {
            return "";
        }
        return PUNCT.matcher(text).replaceAll("");
    }

    private static String abbreviate(String s) {
        return s == null || s.length() <= 36 ? s : s.substring(0, 36) + "...";
    }

    private record ShotCandidate(ObjectNode shotObj, int charStart, int clauseIdx, String anchor,
                                 double startSec, double endSec) {
    }
}
