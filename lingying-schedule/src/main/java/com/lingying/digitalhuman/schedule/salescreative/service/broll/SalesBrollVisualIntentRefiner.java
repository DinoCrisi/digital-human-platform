package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * P0：visualIntent 弱意图检测、规则修补与语义绑定强化（中文侧，镜像 {@link SalesBrollVideoPromptRefiner}）。
 */
@Slf4j
public final class SalesBrollVisualIntentRefiner {

    private static final Pattern PUNCT = Pattern.compile("[，。！？、；：'\"（）\\[\\]【】\\s]+");

    private static final Pattern VAGUE_MOOD = Pattern.compile(
            "(高级感|氛围感|电影感|治愈|梦幻|很有感觉|很有氛围|质感拉满|大片感|史诗感|震撼感|高级感空镜|纪实感空镜)");

    private static final Pattern SHOT_SIZE_CN = Pattern.compile(
            "(特写|近景|中景|远景|全景|35mm|50mm|85mm|焦段|慢推|慢摇|浅景深)");

    private static final Pattern LIGHT_CN = Pattern.compile(
            "(侧光|逆光|主光|45\\s*度|3200K|暖光|冷光|明暗|高光|暗部|体积光|窗光|光影)");

    private static final Pattern ACTION_PATH_CN = Pattern.compile(
            "(从左向右|从右向左|左→右|右→左|水平|下方|下缘|贴着|沿.*表面|接触|指尖|笔锋|缓慢)");

    private static final Pattern CAUSAL_CN = Pattern.compile(
            "(手|手指|指尖|人手|笔|风吹|重力|推开|拉开|放下|拿起|触碰|接触|按住)");

    private static final String[] EVENT_KEYWORDS = {
            "革命", "战乱", "战争", "战役", "起义", "暴动", "逃难", "饥荒", "灾害", "地震", "洪水",
            "破产", "倒闭", "查封", "拍卖", "押房", "拍卖行", "当铺", "战乱街景"
    };

    private static final String[] METAPHOR_PROPS = {
            "撕地图", "碎玻璃", "断链", "锁链", "沉船", "沙漏", "钟表", "天平倾斜", "多米诺",
            "拼图", "裂痕", "破碎的镜子", "燃烧的钞票", "倒塌的积木"
    };

    private static final String[] RISKY_TEXT_SURFACE = {
            "合同", "证书", "保单", "账册", "牌匾", "大字", "正文", "条款"
    };

    private SalesBrollVisualIntentRefiner() {
    }

    /** 统一入口：intentBrief 组装 → 弱意图检测 → 规则修补。 */
    public static String normalizeAndRepair(String anchor, String visualIntent, ObjectNode shot) {
        if (shot != null) {
            ObjectNode brief = SalesBrollVisualIntentAssembler.ensureIntentBrief(shot, anchor);
            if (brief != null && StrUtil.isNotBlank(SalesBrollVisualIntentAssembler.assembleVisualIntent(brief))) {
                SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shot, brief, anchor);
                visualIntent = shot.path("visualIntent").asText(visualIntent);
            }
        }
        List<String> weak = weakIntentReasons(anchor, visualIntent);
        if (!weak.isEmpty()) {
            String repaired = repairByRules(anchor, visualIntent, shot);
            log.info("[销售创作台·空镜视觉意图] anchor={} weak={} repairedExcerpt={}",
                    abbreviate(anchor), weak, abbreviate(repaired));
            if (shot != null) {
                ObjectNode brief = SalesBrollVisualIntentAssembler.ensureIntentBrief(shot, anchor);
                mergeRepairedIntoBrief(brief, repaired, anchor);
                SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shot, brief, anchor);
                return shot.path("visualIntent").asText(repaired);
            }
            return repaired;
        }
        return visualIntent;
    }

    public static List<String> weakIntentReasons(String anchor, String visualIntent) {
        List<String> reasons = new ArrayList<>();
        if (StrUtil.isBlank(anchor)) {
            reasons.add("empty_anchor");
            return reasons;
        }
        String visual = StrUtil.blankToDefault(visualIntent, "");
        if (StrUtil.isBlank(visual) || visual.length() < 12) {
            reasons.add("too_short");
        }
        if (VAGUE_MOOD.matcher(visual).find()) {
            reasons.add("vague_mood");
        }
        if (!hasAdequateLiteralBinding(anchor, visual)) {
            reasons.add("missing_literal_binding");
        }
        if (isMetaphorOnly(anchor, visual)) {
            reasons.add("metaphor_only");
        }
        if (!SHOT_SIZE_CN.matcher(visual).find()) {
            reasons.add("missing_shot_size");
        }
        if (!LIGHT_CN.matcher(visual).find()) {
            reasons.add("missing_lighting");
        }
        if (SalesBrollVideoPromptRefiner.needsDetailedActionPath(anchor, visual)
                && !ACTION_PATH_CN.matcher(visual).find()) {
            reasons.add("missing_action_path");
        }
        if (SalesBrollVideoPromptRefiner.suggestsObjectMotion(anchor, visual)
                && !CAUSAL_CN.matcher(visual).find()) {
            reasons.add("missing_causal_agent");
        }
        if (hasRiskyTextWithoutMitigation(anchor, visual)) {
            reasons.add("risky_text_surface");
        }
        return reasons;
    }

    public static boolean isWeakIntent(String anchor, String visualIntent) {
        return !weakIntentReasons(anchor, visualIntent).isEmpty();
    }

    /** P0：强化语义绑定——事件词硬绑定 + 具象词命中率。 */
    public static boolean hasAdequateLiteralBinding(String anchor, String visualIntent) {
        if (StrUtil.isBlank(anchor) || StrUtil.isBlank(visualIntent)) {
            return false;
        }
        if (isMetaphorOnly(anchor, visualIntent)) {
            return false;
        }
        String normAnchor = normalizeKey(anchor);
        String normVisual = normalizeKey(visualIntent);
        List<String> eventInAnchor = new ArrayList<>();
        for (String kw : EVENT_KEYWORDS) {
            if (normAnchor.contains(normalizeKey(kw))) {
                eventInAnchor.add(normalizeKey(kw));
            }
        }
        if (!eventInAnchor.isEmpty()) {
            for (String kw : eventInAnchor) {
                if (normVisual.contains(kw)) {
                    return true;
                }
            }
            return false;
        }
        List<String> tokens = extractLiteralBindingTokens(anchor);
        if (tokens.isEmpty()) {
            return normVisual.length() >= 8;
        }
        int hits = 0;
        for (String token : tokens) {
            if (normVisual.contains(normalizeKey(token))) {
                hits++;
            }
        }
        return hits >= Math.max(1, (int) Math.ceil(tokens.size() * 0.4));
    }

    /** 象征物画面但 anchor 含事件词且 visual 未体现事件。 */
    public static boolean isMetaphorOnly(String anchor, String visualIntent) {
        if (StrUtil.isBlank(anchor) || StrUtil.isBlank(visualIntent)) {
            return false;
        }
        String normAnchor = normalizeKey(anchor);
        String visual = visualIntent;
        boolean hasEventInAnchor = false;
        for (String kw : EVENT_KEYWORDS) {
            if (normAnchor.contains(normalizeKey(kw))) {
                hasEventInAnchor = true;
                if (visual.contains(kw)) {
                    return false;
                }
            }
        }
        if (!hasEventInAnchor) {
            return false;
        }
        for (String prop : METAPHOR_PROPS) {
            if (visual.contains(prop)) {
                return true;
            }
        }
        if (visual.contains("地图") && (visual.contains("撕") || visual.contains("裂"))
                && normAnchor.contains("战乱")) {
            return true;
        }
        return false;
    }

    public static boolean shouldLlmRefine(String anchor, String visualIntent, ObjectNode shot) {
        List<String> reasons = weakIntentReasons(anchor, visualIntent);
        if (reasons.isEmpty()) {
            return false;
        }
        String sceneType = shot != null ? shot.path(SalesBrollVideoPromptRefiner.FIELD_SCENE_TYPE).asText("") : "";
        if ("HISTORICAL_EVENT".equals(sceneType) || "ABSTRACT_CONCEPT".equals(sceneType)) {
            return true;
        }
        return reasons.contains("metaphor_only")
                || reasons.contains("missing_literal_binding")
                || reasons.contains("missing_action_path")
                || reasons.contains("risky_text_surface");
    }

    /** P3：shotBrief 与 visualIntent 一致性粗检。 */
    public static List<String> shotBriefConsistencyIssues(String anchor, String visualIntent, JsonNode shotBrief) {
        List<String> issues = new ArrayList<>();
        if (shotBrief == null || shotBrief.isMissingNode()) {
            return issues;
        }
        String subjectAction = shotBrief.path("subjectAction").asText("");
        if (StrUtil.isBlank(subjectAction)) {
            issues.add("empty_subject_action");
        }
        if (SalesBrollVideoPromptRefiner.needsDetailedActionPath(anchor, visualIntent)
                && !SalesBrollVideoPromptRefiner.hasActionPath(subjectAction)) {
            issues.add("shotbrief_missing_action_path");
        }
        if (SalesBrollVideoPromptRefiner.suggestsObjectMotion(anchor, visualIntent)
                && !SalesBrollVideoPromptRefiner.hasCausalAgent(subjectAction)) {
            issues.add("shotbrief_missing_causal_agent");
        }
        String prompt = SalesBrollVideoPromptRefiner.assembleFromShotBriefNode(shotBrief);
        if (SalesBrollVideoPromptRefiner.isWeakPrompt(prompt, anchor, visualIntent)) {
            issues.add("assembled_prompt_weak");
        }
        return issues;
    }

    public static List<String> extractLiteralBindingTokens(String anchor) {
        Set<String> tokens = new LinkedHashSet<>();
        if (StrUtil.isBlank(anchor)) {
            return List.of();
        }
        String norm = normalizeKey(anchor);
        for (String kw : EVENT_KEYWORDS) {
            if (norm.contains(normalizeKey(kw))) {
                tokens.add(kw);
            }
        }
        for (String token : SalesBrollVideoPromptRefiner.extractConcreteTokens(anchor, "")) {
            if (token.length() >= 2) {
                tokens.add(token);
            }
        }
        return new ArrayList<>(tokens);
    }

    private static String repairByRules(String anchor, String visualIntent, ObjectNode shot) {
        SalesBrollVideoPromptRefiner.SceneType type =
                SalesBrollVideoPromptRefiner.detectSceneType(anchor, visualIntent);
        if (isMetaphorOnly(anchor, visualIntent)) {
            String eventKw = findPrimaryEventKeyword(anchor);
            if (eventKw != null) {
                return "主体：直接呈现「" + eventKw + "」相关历史/事件环境；动作：街景人群匆匆、商铺关门或道路中断；景别："
                        + SalesBrollVideoPromptRefiner.suggestShotSize(type)
                        + "；光线：" + SalesBrollVideoPromptRefiner.suggestLighting(type)
                        + "；环境：前景烟尘虚化，中景动荡街道，远景建筑；氛围："
                        + SalesBrollVideoPromptRefiner.suggestMood(type)
                        + "；禁止撕地图等无关象征物";
            }
        }
        ObjectNode brief = shot != null
                ? SalesBrollVisualIntentAssembler.ensureIntentBrief(shot, anchor)
                : null;
        if (brief != null) {
            return SalesBrollVisualIntentAssembler.assembleVisualIntent(brief);
        }
        return buildTemplateIntent(anchor, type);
    }

    private static String buildTemplateIntent(String anchor, SalesBrollVideoPromptRefiner.SceneType type) {
        String action = SalesBrollVideoPromptRefiner.needsDetailedActionPath(anchor, "")
                ? "手部沿物体表面从左向右缓慢移动并保持接触"
                : "进行与口播一致的单一时点动作";
        String physics = SalesBrollVideoPromptRefiner.suggestsObjectMotion(anchor, "")
                ? SalesBrollVideoPromptRefiner.buildPhysicsCausalityClause(anchor, "")
                : "物体须由人手驱动，禁止自行移动";
        return "主体：口播「" + abbreviateMax(anchor, 28) + "」字面场景；动作：" + action
                + "；景别：" + SalesBrollVideoPromptRefiner.suggestShotSize(type)
                + "；光线：" + SalesBrollVideoPromptRefiner.suggestLighting(type)
                + "；环境：前景虚化，中景主体，背景层次分明；氛围："
                + SalesBrollVideoPromptRefiner.suggestMood(type) + "；" + physics;
    }

    private static void mergeRepairedIntoBrief(ObjectNode brief, String repaired, String anchor) {
        if (brief == null || StrUtil.isBlank(repaired)) {
            return;
        }
        brief.put(SalesBrollVisualIntentAssembler.BRIEF_SUBJECT,
                "口播「" + abbreviateMax(anchor, 24) + "」字面可视化");
        if (StrUtil.isBlank(brief.path(SalesBrollVisualIntentAssembler.BRIEF_ACTION).asText(""))) {
            brief.put(SalesBrollVisualIntentAssembler.BRIEF_ACTION,
                    extractField(repaired, "动作"));
        }
        if (StrUtil.isBlank(brief.path(SalesBrollVisualIntentAssembler.BRIEF_SHOT_SIZE).asText(""))) {
            brief.put(SalesBrollVisualIntentAssembler.BRIEF_SHOT_SIZE, extractField(repaired, "景别"));
        }
        if (StrUtil.isBlank(brief.path(SalesBrollVisualIntentAssembler.BRIEF_LIGHTING).asText(""))) {
            brief.put(SalesBrollVisualIntentAssembler.BRIEF_LIGHTING, extractField(repaired, "光线"));
        }
    }

    private static String findPrimaryEventKeyword(String anchor) {
        String normAnchor = normalizeKey(anchor);
        String best = null;
        for (String kw : EVENT_KEYWORDS) {
            String normKw = normalizeKey(kw);
            if (!normAnchor.contains(normKw)) {
                continue;
            }
            if (best == null || normKw.length() > normalizeKey(best).length()) {
                best = kw;
            }
        }
        return best;
    }

    private static String extractField(String text, String label) {
        int idx = text.indexOf(label + "：");
        if (idx < 0) {
            return "";
        }
        int start = idx + label.length() + 1;
        int end = text.indexOf('；', start);
        if (end < 0) {
            end = text.length();
        }
        return text.substring(start, end).trim();
    }

    private static boolean hasRiskyTextWithoutMitigation(String anchor, String visualIntent) {
        String combined = anchor + visualIntent;
        boolean risky = false;
        for (String kw : RISKY_TEXT_SURFACE) {
            if (combined.contains(kw)) {
                risky = true;
                break;
            }
        }
        if (!risky) {
            return false;
        }
        return !(visualIntent.contains("空白") || visualIntent.contains("虚焦")
                || visualIntent.contains("印章") || visualIntent.contains("背面")
                || visualIntent.contains("笔锋") || visualIntent.contains("blur"));
    }

    private static String normalizeKey(String text) {
        if (text == null) {
            return "";
        }
        return PUNCT.matcher(text).replaceAll("");
    }

    private static String abbreviate(String s) {
        if (s == null || s.length() <= 36) {
            return s == null ? "" : s;
        }
        return s.substring(0, 36) + "...";
    }

    private static String abbreviateMax(String s, int max) {
        if (s == null || s.length() <= max) {
            return s == null ? "" : s;
        }
        return s.substring(0, max) + "...";
    }
}
