package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/**
 * P1：将结构化 intentBrief 组装为 visualIntent，并与 suggested* 字段对齐。
 */
public final class SalesBrollVisualIntentAssembler {

    public static final String FIELD_INTENT_BRIEF = "intentBrief";
    public static final String BRIEF_SUBJECT = "subject";
    public static final String BRIEF_ACTION = "action";
    public static final String BRIEF_SHOT_SIZE = "shotSize";
    public static final String BRIEF_LIGHTING = "lighting";
    public static final String BRIEF_ENVIRONMENT = "environment";
    public static final String BRIEF_MOOD = "mood";
    public static final String BRIEF_PHYSICS_NOTE = "physicsNote";
    public static final String BRIEF_LITERAL_BINDING = "literalBinding";

    private SalesBrollVisualIntentAssembler() {
    }

    /** 从 shot 读取 intentBrief；若无则尝试从现有字段构造。 */
    public static ObjectNode ensureIntentBrief(ObjectNode shot, String anchor) {
        if (shot == null) {
            return null;
        }
        JsonNode existing = shot.get(FIELD_INTENT_BRIEF);
        if (existing instanceof ObjectNode brief && hasMeaningfulBrief(brief)) {
            return brief;
        }
        ObjectNode built = shot.objectNode();
        String visual = shot.path("visualIntent").asText("");
        SalesBrollVideoPromptRefiner.SceneType type =
                SalesBrollVideoPromptRefiner.detectSceneType(anchor, visual);
        built.put(BRIEF_SUBJECT, inferSubject(anchor, visual, type));
        built.put(BRIEF_ACTION, inferAction(anchor, visual));
        built.put(BRIEF_SHOT_SIZE, firstNonBlank(
                shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_SHOT_SIZE).asText(""),
                SalesBrollVideoPromptRefiner.suggestShotSize(type)));
        built.put(BRIEF_LIGHTING, firstNonBlank(
                shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_LIGHTING).asText(""),
                SalesBrollVideoPromptRefiner.suggestLighting(type)));
        built.put(BRIEF_ENVIRONMENT, inferEnvironment(anchor, visual, type));
        built.put(BRIEF_MOOD, firstNonBlank(
                shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_MOOD).asText(""),
                SalesBrollVideoPromptRefiner.suggestMood(type)));
        built.put(BRIEF_PHYSICS_NOTE, inferPhysicsNote(anchor, visual));
        ArrayNode bindings = built.putArray(BRIEF_LITERAL_BINDING);
        for (String token : SalesBrollVisualIntentRefiner.extractLiteralBindingTokens(anchor)) {
            bindings.add(token);
        }
        shot.set(FIELD_INTENT_BRIEF, built);
        return built;
    }

    public static void applyIntentBriefToShot(ObjectNode shot, ObjectNode brief, String anchor) {
        if (shot == null || brief == null) {
            return;
        }
        shot.set(FIELD_INTENT_BRIEF, brief);
        String assembled = assembleVisualIntent(brief);
        if (StrUtil.isNotBlank(assembled)) {
            shot.put("visualIntent", assembled);
        }
        if (StrUtil.isNotBlank(brief.path(BRIEF_SHOT_SIZE).asText(""))) {
            shot.put(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_SHOT_SIZE, brief.path(BRIEF_SHOT_SIZE).asText());
        }
        if (StrUtil.isNotBlank(brief.path(BRIEF_LIGHTING).asText(""))) {
            shot.put(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_LIGHTING, brief.path(BRIEF_LIGHTING).asText());
        }
        if (StrUtil.isNotBlank(brief.path(BRIEF_MOOD).asText(""))) {
            shot.put(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_MOOD, brief.path(BRIEF_MOOD).asText());
        }
        if (StrUtil.isBlank(shot.path(SalesBrollVideoPromptRefiner.FIELD_SCENE_TYPE).asText(""))) {
            shot.put(SalesBrollVideoPromptRefiner.FIELD_SCENE_TYPE,
                    SalesBrollVideoPromptRefiner.detectSceneType(anchor, shot.path("visualIntent").asText("")).name());
        }
    }

    public static String assembleVisualIntent(ObjectNode brief) {
        if (brief == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        appendPart(parts, "主体", brief.path(BRIEF_SUBJECT).asText(""));
        appendPart(parts, "动作", brief.path(BRIEF_ACTION).asText(""));
        appendPart(parts, "景别", brief.path(BRIEF_SHOT_SIZE).asText(""));
        appendPart(parts, "光线", brief.path(BRIEF_LIGHTING).asText(""));
        appendPart(parts, "环境", brief.path(BRIEF_ENVIRONMENT).asText(""));
        appendPart(parts, "氛围", brief.path(BRIEF_MOOD).asText(""));
        String physics = brief.path(BRIEF_PHYSICS_NOTE).asText("");
        if (StrUtil.isNotBlank(physics)) {
            parts.add(physics.trim());
        }
        return String.join("；", parts);
    }

    /** P3：从阶段二 shotBrief 反写精简 intentBrief / visualIntent。 */
    public static void syncFromShotBrief(ObjectNode shot, JsonNode shotBrief, String anchor) {
        if (shot == null || shotBrief == null || shotBrief.isMissingNode()) {
            return;
        }
        ObjectNode brief = shot.has(FIELD_INTENT_BRIEF) && shot.get(FIELD_INTENT_BRIEF) instanceof ObjectNode existing
                ? existing.deepCopy()
                : shot.objectNode();
        brief.put(BRIEF_SUBJECT, firstNonBlank(
                brief.path(BRIEF_SUBJECT).asText(""),
                summarizeSubjectAction(shotBrief.path("subjectAction").asText(""), anchor)));
        brief.put(BRIEF_ACTION, firstNonBlank(
                brief.path(BRIEF_ACTION).asText(""),
                shotBrief.path("subjectAction").asText("")));
        brief.put(BRIEF_SHOT_SIZE, firstNonBlank(
                brief.path(BRIEF_SHOT_SIZE).asText(""),
                shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_SHOT_SIZE).asText(""),
                translateCameraToChinese(shotBrief.path("cameraMovement").asText(""))));
        brief.put(BRIEF_LIGHTING, firstNonBlank(
                brief.path(BRIEF_LIGHTING).asText(""),
                shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_LIGHTING).asText(""),
                shotBrief.path("lighting").asText("")));
        brief.put(BRIEF_ENVIRONMENT, firstNonBlank(
                brief.path(BRIEF_ENVIRONMENT).asText(""),
                shotBrief.path("environmentLayers").asText("")));
        brief.put(BRIEF_MOOD, firstNonBlank(
                brief.path(BRIEF_MOOD).asText(""),
                shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_MOOD).asText(""),
                shotBrief.path("moodTone").asText("")));
        String physics = firstNonBlank(
                brief.path(BRIEF_PHYSICS_NOTE).asText(""),
                shotBrief.path("negatives").asText(""));
        if (StrUtil.isNotBlank(physics)) {
            brief.put(BRIEF_PHYSICS_NOTE, "物理约束：" + abbreviate(physics, 120));
        }
        shot.set(FIELD_INTENT_BRIEF, brief);
        String assembled = assembleVisualIntent(brief);
        if (StrUtil.isNotBlank(assembled)) {
            shot.put("visualIntent", assembled);
        }
        shot.put("visualIntentSyncedFromShotBrief", true);
    }

    private static boolean hasMeaningfulBrief(ObjectNode brief) {
        return StrUtil.isNotBlank(brief.path(BRIEF_SUBJECT).asText(""))
                || StrUtil.isNotBlank(brief.path(BRIEF_ACTION).asText(""));
    }

    private static String inferSubject(String anchor, String visual, SalesBrollVideoPromptRefiner.SceneType type) {
        List<String> tokens = SalesBrollVisualIntentRefiner.extractLiteralBindingTokens(anchor);
        if (!tokens.isEmpty()) {
            return "直接呈现口播核心「" + String.join("、", tokens.subList(0, Math.min(3, tokens.size()))) + "」";
        }
        if (StrUtil.isNotBlank(visual) && visual.length() > 8) {
            return visual.length() > 48 ? visual.substring(0, 48) : visual;
        }
        return switch (type) {
            case HISTORICAL_EVENT -> "口播「" + abbreviate(anchor, 24) + "」对应的历史/事件环境";
            case OBJECT_ACTION -> "口播「" + abbreviate(anchor, 24) + "」中的道具与手部操作";
            case FAMILY_HAND -> "家庭场景中的手部与物件互动";
            case ABSTRACT_CONCEPT -> "单一具象道具代表口播概念";
            case GENERAL -> "口播「" + abbreviate(anchor, 24) + "」的可拍摄场景";
        };
    }

    private static String inferAction(String anchor, String visual) {
        String combined = (StrUtil.nullToEmpty(anchor) + " " + StrUtil.nullToEmpty(visual)).trim();
        if (SalesBrollVideoPromptRefiner.needsDetailedActionPath(anchor, visual)) {
            String clause = SalesBrollVideoPromptRefiner.buildActionKinematicsClause(anchor, visual);
            if (StrUtil.isNotBlank(clause)) {
                return clause;
            }
            return "手部沿物体表面从左向右缓慢移动，指尖保持接触";
        }
        if (containsAny(combined, "签字", "书写", "写", "盖章")) {
            return "笔锋接触纸面缓慢落笔，墨迹逐步生成";
        }
        if (containsAny(combined, "打开", "翻开", "递", "放", "摆")) {
            return "单手可见地将物件从桌面一侧向另一侧平稳移动";
        }
        return "进行与口播句意一致的单一时点动作，动作幅度克制";
    }

    private static String inferEnvironment(String anchor, String visual, SalesBrollVideoPromptRefiner.SceneType type) {
        if (StrUtil.isNotBlank(visual) && (visual.contains("前景") || visual.contains("背景") || visual.contains("环境"))) {
            return "前景虚化遮挡，中景主体，背景层次分明";
        }
        return switch (type) {
            case HISTORICAL_EVENT -> "前景烟尘或招牌虚化，中景街道，远景建筑剪影";
            case OBJECT_ACTION -> "前景桌沿虚化，中景手部与道具，背景压暗";
            case FAMILY_HAND -> "室内窗光背景柔焦，桌面生活物件";
            case ABSTRACT_CONCEPT -> "极简背景，单一主体";
            case GENERAL -> "前景虚化边缘，中景主体，背景自然衰减";
        };
    }

    private static String inferPhysicsNote(String anchor, String visual) {
        if (SalesBrollVideoPromptRefiner.suggestsObjectMotion(anchor, visual)) {
            return SalesBrollVideoPromptRefiner.buildPhysicsCausalityClause(anchor, visual);
        }
        return "物体须由人手或自然力驱动，禁止无接触自行移动";
    }

    private static String summarizeSubjectAction(String subjectAction, String anchor) {
        if (StrUtil.isBlank(subjectAction)) {
            return "口播「" + abbreviate(anchor, 20) + "」对应画面主体";
        }
        return subjectAction.length() > 80 ? subjectAction.substring(0, 80) : subjectAction;
    }

    private static String translateCameraToChinese(String cameraMovement) {
        if (StrUtil.isBlank(cameraMovement)) {
            return "";
        }
        String lower = cameraMovement.toLowerCase();
        if (lower.contains("close")) {
            return "特写，85mm 慢推";
        }
        if (lower.contains("wide")) {
            return "远景，35mm 慢摇";
        }
        if (lower.contains("medium")) {
            return "中景，50mm 慢推";
        }
        return "中景，50mm 轻微手持呼吸感";
    }

    private static void appendPart(List<String> parts, String label, String value) {
        if (StrUtil.isNotBlank(value)) {
            parts.add(label + "：" + value.trim());
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (StrUtil.isNotBlank(v)) {
                return v.trim();
            }
        }
        return "";
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static String abbreviate(String s, int max) {
        if (s == null || s.length() <= max) {
            return s == null ? "" : s;
        }
        return s.substring(0, max) + "...";
    }
}
