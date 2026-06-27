package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 空镜 Seedance videoPrompt 质量检测、五维结构化模板、硬约束润色。
 * 规范与语序见 {@link SalesBrollVideoPromptSpec}。
 */
public final class SalesBrollVideoPromptRefiner {

    private static final int MIN_PROMPT_CHARS = 80;
    private static final int MAX_PROMPT_WORDS = 120;

    private static final Pattern VAGUE_PHRASE = Pattern.compile(
            "(?i)(beautiful scene|emotional moment|atmospheric mood|generic b-?roll|illustrating:?\\s*$|"
                    + "cinematic mood|stunning scenery|heartwarming moment|inspiring scene|b-roll showing nothing specific|"
                    + "high quality|8k|masterpiece|ultra realistic|hyper realistic|"
                    + "高级感|氛围感|电影感|治愈|梦幻|很有感觉)");

    private static final Pattern ABSTRACT_WORD = Pattern.compile(
            "(?i)\\b(cinematic|atmospheric|emotional|dreamy|stunning|beautiful|masterpiece|aesthetic|moody)\\b");

    private static final Pattern LIGHT_DIRECTION = Pattern.compile(
            "(?i)(\\d+\\s*°|side light|backlight|rim light|key light|from (the )?(left|right|top|window)|"
                    + "侧光|逆光|主光|45|warm key|cool fill|shadow ratio|volume light|volumetric|"
                    + "low.?key|high.?contrast|\\d+%\\s*(highlight|shadow|dark))");

    private static final Pattern SHOT_SIZE = Pattern.compile(
            "(?i)(extreme close|close.?up|medium shot|wide shot|long shot|establishing|"
                    + "\\b(35|50|85|135)mm\\b|macro|over.?the.?shoulder)");

    private static final Pattern FOREGROUND_LAYER = Pattern.compile(
            "(?i)(foreground|blurred edge|out.?of.?focus foreground|partial occlusion|"
                    + "前景|虚化前景|dust in (the )?light|leaf edge|door frame|table edge)");

    private static final Pattern CAMERA_MOVE = Pattern.compile(
            "(?i)(handheld|push.?in|dolly|pan|tilt|tracking|slow (push|pan)|breathing|micro.?movement)");

    /** 动作已写明运动方向/轨迹/相对位置 */
    private static final Pattern ACTION_PATH = Pattern.compile(
            "(?i)(left.?to.?right|right.?to.?left|horizontally|horizontal path|along the (bottom|baseline|edge)|"
                    + "just below|under the (printed |text |line |characters)|below the (text|line|characters)|"
                    + "parallel to (the )?(text|baseline|line)|from (the )?left (edge|side)|toward the right|"
                    + "rightward|leftward|not vertical|no vertical|top-down|bottom.?up|along the (desk|paper|surface) (edge|plane))");

    private static final Pattern VAGUE_TRACE_VERB = Pattern.compile(
            "(?i)\\b(trace|tracing|swipe|swiping|glide|gliding|pass over|passing over|run (a )?finger|finger over)\\b");

    /** 已写明运动因果（人手、自然力等） */
    private static final Pattern CAUSAL_AGENT = Pattern.compile(
            "(?i)(\\bhand(s)?\\b|\\bfinger|\\bfingertip|\\bpen tip|\\bwind\\b|\\bbreeze|\\bgravity|\\bperson|\\bworker|"
                    + "pushing|pulling|placing|holding|currently|touching|picked up|set down|turning (the )?handle|"
                    + "hand.*opening|opening.*hand|caused by|in contact|resting on|pressed against|sunbeam|air current|"
                    + "dust.*wind|gentle wind|rain.*window|falling from|remain static|remains static)");

    /** 物体疑似「自行运动」、易穿帮的表述（不含 negation 中的 no/not） */
    private static final Pattern RISKY_SELF_MOTION = Pattern.compile(
            "(?i)(\\b(paper|document|contract|key|box|door|coin|card|file|envelope|seal|folder)\\s+"
                    + "(slides|floats|flies|rotates|spins|opens|closes|lifts|rises|shifts|tilts)\\b|"
                    + "\\b(slides|floats|flies)\\s+(across|over)\\s+(the\\s+)?(desk|table|paper|document)|"
                    + "\\bfloating\\s+(paper|document|key|contract|card)\\b|"
                    + "\\bopens? by itself\\b|\\bcloses? by itself\\b|"
                    + "\\bmoves on its own\\b|self.?opening|self.?closing|telekinesis|levitat)");

    private static final Pattern FILM_REALISM = Pattern.compile(
            "(?i)(film grain|subtle grain|vignette|handheld|breathing|off.?center|rule.?of.?thirds|"
                    + "foreground occlusion|volume light|volumetric|sunbeam|low saturation)");

    private static final String PROMPT_PREFIX = SalesBrollVideoPromptSpec.PROMPT_PREFIX;

    private static final String STANDARD_NEGATIVES = SalesBrollVideoPromptSpec.STANDARD_NEGATIVES;

    private static final String PHYSICAL_REALISM_CONSTRAINTS = SalesBrollVideoPromptSpec.PHYSICAL_REALISM;

    private static final String CAUSALITY_REMINDER =
            "all motion caused by visible hands natural wind or gravity not autonomous object movement";

    public static final String FIELD_SUGGESTED_SHOT_SIZE = "suggestedShotSize";
    public static final String FIELD_SUGGESTED_LIGHTING = "suggestedLighting";
    public static final String FIELD_SUGGESTED_MOOD = "suggestedMood";
    public static final String FIELD_SCENE_TYPE = "sceneType";

    private SalesBrollVideoPromptRefiner() {
    }

    public enum SceneType {
        HISTORICAL_EVENT,
        OBJECT_ACTION,
        ABSTRACT_CONCEPT,
        FAMILY_HAND,
        GENERAL
    }

    /** 根据 anchor/visualIntent 推断场景类型并给出镜头包建议（注入 LLM user 上下文） */
    public static String buildShotBriefHints(String scriptAnchor, String visualIntent) {
        SceneType type = detectSceneType(scriptAnchor, visualIntent);
        String base = switch (type) {
            case HISTORICAL_EVENT -> """
                    sceneType=HISTORICAL_EVENT
                    suggested: wide or medium shot, 35mm slow pan, low saturation, strong light-dark contrast, \
                    dust drifting only in visible sunbeam wind not random float, static buildings, \
                    deserted street or period environment, no symbolic unrelated props, no objects moving alone""";
            case OBJECT_ACTION -> """
                    sceneType=OBJECT_ACTION
                    suggested: medium or close-up, 50-85mm slow push-in, 45-degree side key light ~30%% highlights, \
                    hands/props in mid-action on desk or counter, matte paper or worn wood texture, \
                    if finger traces text: specify left-to-right horizontally just below printed line not vertical swipe""";
            case ABSTRACT_CONCEPT -> """
                    sceneType=ABSTRACT_CONCEPT
                    suggested: close-up on one concrete prop representing the idea, 85mm shallow DOF, \
                    high contrast side light, minimal background, one clear in-progress action""";
            case FAMILY_HAND -> """
                    sceneType=FAMILY_HAND
                    suggested: medium shot hands only no face, 50mm slight handheld breathing, warm key light, \
                    domestic Chinese interior, soft background blur""";
            case GENERAL -> """
                    sceneType=GENERAL
                    suggested: medium shot, 50mm slow push-in, side key light with clear shadows, \
                    foreground blur edge, mainland China setting""";
        };
        StringBuilder hints = new StringBuilder(base);
        String kinematics = buildActionKinematicsClause(scriptAnchor, visualIntent);
        if (StrUtil.isNotBlank(kinematics)) {
            hints.append("\nactionKinematicsRequired: ").append(kinematics);
        }
        if (suggestsObjectMotion(scriptAnchor, visualIntent)) {
            hints.append("\nphysicsCausalityRequired: ")
                    .append(buildPhysicsCausalityClause(scriptAnchor, visualIntent));
        }
        return hints.toString();
    }

    public static SceneType detectSceneType(String scriptAnchor, String visualIntent) {
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        if (combined.isEmpty()) {
            return SceneType.GENERAL;
        }
        if (containsAny(combined, "革命", "战乱", "战争", "起义", "逃难", "饥荒", "灾害", "地震", "洪水", "街景", "1910")) {
            return SceneType.HISTORICAL_EVENT;
        }
        if (containsAny(combined, "合同", "证书", "签字", "笔", "账", "押房", "当铺", "拍卖", "理财", "银行", "钥匙", "盒")) {
            return SceneType.OBJECT_ACTION;
        }
        if (containsAny(combined, "家庭", "资产", "隔离", "受益", "投保", "保险", "债务")) {
            return SceneType.FAMILY_HAND;
        }
        if (containsAny(combined, "风险", "概念", "理念", "逻辑", "思维", "意识")) {
            return SceneType.ABSTRACT_CONCEPT;
        }
        return SceneType.GENERAL;
    }

    /** 从 LLM 返回的 shotBrief 节点按 SalesBrollVideoPromptSpec 视频高阶语序拼接英文 prompt */
    public static String assembleFromShotBriefNode(JsonNode brief) {
        return SalesBrollVideoPromptSpec.assembleFromShotBriefNode(brief);
    }

    public static String assembleFromShotBrief(String subjectAction, String lighting, String lensMovement,
                                               String environmentLayers, String materialDetail, String negatives) {
        return assembleFromShotBrief(subjectAction, lighting, lensMovement, environmentLayers, materialDetail, "", negatives);
    }

    /** 兼容旧调用：参数顺序 subject, lighting, lens, env, material, negatives → 内部按视频语序重排 */
    public static String assembleFromShotBrief(String subjectAction, String lighting, String lensMovement,
                                               String environmentLayers, String materialDetail,
                                               String moodTone, String negatives) {
        return SalesBrollVideoPromptSpec.assembleVideoPrompt(
                lensMovement, environmentLayers, subjectAction, lighting, materialDetail, moodTone, negatives);
    }

    /** 阶段一规划字段缺省时，按场景类型补 suggestedShotSize / suggestedLighting / sceneType */
    public static void fillDefaultPlanningHints(ObjectNode shot, String scriptAnchor, String visualIntent) {
        if (shot == null) {
            return;
        }
        SceneType type = detectSceneType(scriptAnchor, visualIntent);
        if (StrUtil.isBlank(shot.path(FIELD_SCENE_TYPE).asText())) {
            shot.put(FIELD_SCENE_TYPE, type.name());
        }
        if (StrUtil.isBlank(shot.path(FIELD_SUGGESTED_SHOT_SIZE).asText())) {
            shot.put(FIELD_SUGGESTED_SHOT_SIZE, suggestShotSize(type));
        }
        if (StrUtil.isBlank(shot.path(FIELD_SUGGESTED_LIGHTING).asText())) {
            shot.put(FIELD_SUGGESTED_LIGHTING, suggestLighting(type));
        }
        if (StrUtil.isBlank(shot.path(FIELD_SUGGESTED_MOOD).asText())) {
            shot.put(FIELD_SUGGESTED_MOOD, suggestMood(type));
        }
    }

    public static String suggestShotSize(String scriptAnchor, String visualIntent) {
        return suggestShotSize(detectSceneType(scriptAnchor, visualIntent));
    }

    public static String suggestLighting(String scriptAnchor, String visualIntent) {
        return suggestLighting(detectSceneType(scriptAnchor, visualIntent));
    }

    public static String suggestShotSize(SceneType type) {
        return switch (type) {
            case HISTORICAL_EVENT -> "远景或中景，35mm 慢摇";
            case OBJECT_ACTION -> "中景或特写，85mm 慢推";
            case ABSTRACT_CONCEPT -> "特写，85mm 浅景深";
            case FAMILY_HAND -> "中景，50mm 跟手";
            case GENERAL -> "中景，50mm 慢推";
        };
    }

    public static String suggestLighting(SceneType type) {
        return switch (type) {
            case HISTORICAL_EVENT -> "低饱和侧逆光，体积光尘埃，70% 暗部 30% 亮部";
            case OBJECT_ACTION -> "45 度侧主光，暖 3200K，桌面约 30% 高光";
            case ABSTRACT_CONCEPT -> "单侧硬光，高对比阴影，背景压暗";
            case FAMILY_HAND -> "窗侧柔光，暖色主光，室内 domestic 光比";
            case GENERAL -> "45 度侧光，中等对比，自然室内衰减";
        };
    }

    public static String suggestMood(SceneType type) {
        return switch (type) {
            case HISTORICAL_EVENT -> "低饱和纪实色调，压抑留白，无梦幻滤镜";
            case OBJECT_ACTION -> "冷静纪实，低饱和，事实陈述感";
            case ABSTRACT_CONCEPT -> "高对比留白，克制单色调";
            case FAMILY_HAND -> "暖调低饱和，柔和 domestic 纪实";
            case GENERAL -> "低饱和纪录片色调，克制对比";
        };
    }

    public static boolean isWeakPrompt(String prompt, String scriptAnchor, String visualIntent) {
        return isWeakPrompt(prompt, scriptAnchor, visualIntent, MAX_PROMPT_WORDS, List.of());
    }

    public static boolean isWeakPrompt(String prompt, String scriptAnchor, String visualIntent,
                                       int maxWords, List<String> blockedPhrases) {
        return !weakPromptReasons(prompt, scriptAnchor, visualIntent, maxWords, blockedPhrases).isEmpty();
    }

    /** 返回弱 prompt 原因列表，空列表表示通过质量校验 */
    public static List<String> weakPromptReasons(String prompt, String scriptAnchor, String visualIntent) {
        return weakPromptReasons(prompt, scriptAnchor, visualIntent, MAX_PROMPT_WORDS, List.of());
    }

    public static List<String> weakPromptReasons(String prompt, String scriptAnchor, String visualIntent,
                                                int maxWords, List<String> blockedPhrases) {
        List<String> reasons = new ArrayList<>();
        if (StrUtil.isBlank(prompt)) {
            reasons.add("empty");
            return reasons;
        }
        String p = prompt.trim();
        if (p.length() < MIN_PROMPT_CHARS) {
            reasons.add("too_short");
        }
        if (wordCount(p) > maxWords) {
            reasons.add("too_long");
        }
        if (VAGUE_PHRASE.matcher(p).find()) {
            reasons.add("vague_phrase");
        }
        if (countMatches(ABSTRACT_WORD, p) > 2) {
            reasons.add("too_many_abstract_words");
        }
        if (containsBlockedPhrase(p, blockedPhrases)) {
            reasons.add("blocked_phrase");
        }
        if (!hasLightDirection(p)) {
            reasons.add("missing_light_direction");
        }
        if (!hasShotSize(p)) {
            reasons.add("missing_shot_size");
        }
        if (!hasForegroundLayer(p) && !hasCameraMove(p)) {
            reasons.add("missing_foreground_or_camera_move");
        }
        if (!hasFilmRealismCue(p)) {
            reasons.add("missing_film_realism_cue");
        }
        String lower = p.toLowerCase(Locale.ROOT);
        int concreteHits = 0;
        for (String token : extractConcreteTokens(scriptAnchor, visualIntent)) {
            if (lower.contains(token.toLowerCase(Locale.ROOT))) {
                concreteHits++;
            }
        }
        if (!extractConcreteTokens(scriptAnchor, visualIntent).isEmpty() && concreteHits == 0) {
            reasons.add("missing_concrete_tokens");
        }
        long actionWords = Pattern.compile(
                "(?i)\\b(holding|placing|opening|closing|walking|typing|transferring|stacking|"
                        + "staring|gathering|locking|signing|counting|reading|writing|tracing|pouring|"
                        + "pushing|pulling|turning|flipping|tapping|scrolling|closing|sealing|"
                        + "currently|placing|handing|stacking|closing|shuttering|crowding|drifting)\\b")
                .matcher(p).results().count();
        if (actionWords < 1) {
            reasons.add("missing_action_verb");
        }
        if (needsDetailedActionPath(scriptAnchor, visualIntent) && !hasActionPath(p)) {
            reasons.add("missing_action_path");
        }
        if (hasRiskySelfMotion(p)) {
            reasons.add("risky_self_motion");
        }
        if (!hasCausalAgent(p) && suggestsObjectMotion(scriptAnchor, visualIntent)) {
            reasons.add("missing_causal_agent");
        }
        return reasons;
    }

    public static boolean hasCausalAgent(String prompt) {
        return CAUSAL_AGENT.matcher(prompt).find();
    }

    public static boolean hasRiskySelfMotion(String prompt) {
        if (StrUtil.isBlank(prompt)) {
            return false;
        }
        Matcher matcher = RISKY_SELF_MOTION.matcher(prompt);
        while (matcher.find()) {
            int start = matcher.start();
            String before = prompt.substring(Math.max(0, start - 10), start).toLowerCase(Locale.ROOT);
            if (!before.matches(".*\\b(no|not|without|never)\\s+$")) {
                return true;
            }
        }
        return false;
    }

    /** anchor/visual 涉及可动物体时，prompt 须写明人手或自然力等因果 */
    public static boolean suggestsObjectMotion(String scriptAnchor, String visualIntent) {
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        if (combined.isEmpty()) {
            return false;
        }
        return containsAny(combined, "合同", "纸", "钥匙", "盒", "门", "笔", "递", "放", "开", "关", "翻",
                "滑", "飘", "落", "签字", "盖章", "尘埃", "雨", "风", "移动", "打开", "关闭", "推", "拉");
    }

    public static boolean hasActionPath(String prompt) {
        return ACTION_PATH.matcher(prompt).find();
    }

    /** visualIntent/anchor 含划过、点向文字等，需写明运动方向与相对位置 */
    public static boolean needsDetailedActionPath(String scriptAnchor, String visualIntent) {
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        if (combined.isEmpty()) {
            return false;
        }
        return containsAny(combined, "划过", "滑过", "掠过", "抚过", "点划", "点向", "指尖", "指节",
                "字样", "文字行", "条款", "年金", "合同行", "下划线", "划过字");
    }

    public static boolean containsBlockedPhrase(String prompt, List<String> blockedPhrases) {
        if (StrUtil.isBlank(prompt) || blockedPhrases == null || blockedPhrases.isEmpty()) {
            return false;
        }
        String lower = prompt.toLowerCase(Locale.ROOT);
        for (String phrase : blockedPhrases) {
            if (StrUtil.isNotBlank(phrase) && lower.contains(phrase.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** legacy 配置下使用的宽松质量校验 */
    public static boolean isWeakPromptLegacy(String prompt, String scriptAnchor, String visualIntent) {
        if (StrUtil.isBlank(prompt)) {
            return true;
        }
        String p = prompt.trim();
        if (p.length() < 60) {
            return true;
        }
        return VAGUE_PHRASE.matcher(p).find();
    }

    public static boolean hasLightDirection(String prompt) {
        return LIGHT_DIRECTION.matcher(prompt).find();
    }

    public static boolean hasShotSize(String prompt) {
        return SHOT_SIZE.matcher(prompt).find();
    }

    public static boolean hasForegroundLayer(String prompt) {
        return FOREGROUND_LAYER.matcher(prompt).find();
    }

    public static boolean hasCameraMove(String prompt) {
        return CAMERA_MOVE.matcher(prompt).find();
    }

    public static boolean hasFilmRealismCue(String prompt) {
        return FILM_REALISM.matcher(prompt).find();
    }

    /** LLM 不可用或精修失败时，按场景类型拼结构化 prompt（SalesBrollVideoPromptSpec 语序） */
    public static String buildFromAnchorAndIntent(String scriptAnchor, String visualIntent) {
        SceneType type = detectSceneType(scriptAnchor, visualIntent);
        String subject = buildSubjectClause(scriptAnchor, visualIntent);
        String lighting = switch (type) {
            case HISTORICAL_EVENT -> "45-degree side backlight, dust volume light in visible sunbeam wind, "
                    + "70% shadow 30% highlight, low saturation, cool ambient warm rim bounce";
            case OBJECT_ACTION -> "45-degree side key light, warm 3200K key, ~30% highlights on desk, "
                    + "clear cast shadows, warm wall bounce on paper edge";
            case ABSTRACT_CONCEPT -> "single side key light, high shadow contrast 80% dark, shallow DOF";
            case FAMILY_HAND -> "soft warm window side light, gentle fill, domestic interior tones";
            case GENERAL -> "45-degree side key light, moderate contrast, natural indoor light falloff";
        };
        String camera = switch (type) {
            case HISTORICAL_EVENT -> "35mm wide shot, slow pan with slight handheld breathing, "
                    + "off-center framing, diagonal street lines receding";
            case OBJECT_ACTION -> "85mm close-up, slow push-in, micro handheld drift, "
                    + "subject off rule-of-thirds";
            case ABSTRACT_CONCEPT -> "85mm close-up, subtle breathing, off-center single prop";
            case FAMILY_HAND -> "50mm medium shot, slow follow hand movement, slight foreground table blur";
            case GENERAL -> "50mm medium shot, slow push-in with slight handheld breathing, imperfect framing";
        };
        String env = switch (type) {
            case HISTORICAL_EVENT -> "foreground blurred street edge partial occlusion, mid-ground period shopfronts, "
                    + "deep background haze, mainland China, near-dense far-sparse depth";
            case OBJECT_ACTION -> "foreground out-of-focus paper edge occlusion, mid-ground hands and props on worn wood desk";
            case ABSTRACT_CONCEPT -> "minimal blurred background, single prop off rule-of-thirds";
            case FAMILY_HAND -> "foreground table edge blur, soft home interior mid-ground layers";
            case GENERAL -> "foreground blur occlusion, layered domestic or office environment depth";
        };
        String material = "matte paper texture, natural material wear, subtle film grain, soft natural vignette";
        String mood = switch (type) {
            case HISTORICAL_EVENT -> "low saturation documentary tone, restrained contrast, factual not fantasy";
            case OBJECT_ACTION -> "calm factual documentary tone, low saturation";
            case ABSTRACT_CONCEPT -> "high contrast minimal tone, negative space";
            case FAMILY_HAND -> "warm low-saturation domestic documentary tone";
            case GENERAL -> "low saturation restrained documentary tone";
        };
        return polish(assembleFromShotBrief(subject, lighting, camera, env, material, mood, STANDARD_NEGATIVES),
                scriptAnchor, visualIntent);
    }

    public static String polish(String prompt, String scriptAnchor, String visualIntent) {
        return polish(prompt, scriptAnchor, visualIntent, MAX_PROMPT_WORDS);
    }

    public static String polish(String prompt, String scriptAnchor, String visualIntent, int maxWords) {
        if (StrUtil.isBlank(prompt)) {
            return buildFromAnchorAndIntent(scriptAnchor, visualIntent);
        }
        String p = prompt.trim();
        String lower = p.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("vertical") && !lower.startsWith("cinematic")) {
            p = PROMPT_PREFIX + p;
            lower = p.toLowerCase(Locale.ROOT);
        }
        if (!lower.contains("9:16")) {
            p = p.replaceFirst("(?i)^Vertical", "Vertical 9:16");
            if (!p.toLowerCase(Locale.ROOT).contains("9:16")) {
                p = "Vertical 9:16 documentary b-roll, " + p;
            }
        }
        p = enrichActionKinematics(p, scriptAnchor, visualIntent);
        p = enrichPhysicsCausality(p, scriptAnchor, visualIntent);
        lower = p.toLowerCase(Locale.ROOT);
        if (!hasLightDirection(p)) {
            p = p + ", 45-degree side key light with clear shadow falloff";
        }
        if (!hasShotSize(p)) {
            p = p + ", 50mm medium shot";
        }
        if (!hasCameraMove(p)) {
            p = p + ", slow push-in with slight handheld breathing";
        }
        if (!hasForegroundLayer(p)) {
            p = p + ", blurred foreground edge partial occlusion for depth";
        }
        if (!hasFilmRealismCue(p)) {
            p = p + ", " + SalesBrollVideoPromptSpec.FILM_REALISM_SUFFIX;
        }
        lower = p.toLowerCase(Locale.ROOT);
        if (!lower.contains("off-center") && !lower.contains("rule-of-thirds")
                && !lower.contains("off center") && !lower.contains("imperfect framing")) {
            p = p + ", " + SalesBrollVideoPromptSpec.ANTI_STAGED_SUFFIX;
        }
        if (!lower.contains("no human face") && !lower.contains("no face")) {
            p = p + ", no human face visible";
        }
        if (!lower.contains("no subtitle") && !lower.contains("no watermark")) {
            p = p + ", " + STANDARD_NEGATIVES;
        }
        lower = p.toLowerCase(Locale.ROOT);
        if (!lower.contains("physically plausible") && !lower.contains("visible cause")
                && !lower.contains("by themselves")) {
            p = p + ", " + PHYSICAL_REALISM_CONSTRAINTS;
        }
        if (!lower.contains("autonomous object") && !lower.contains("autonomous movement")) {
            p = p + ", " + CAUSALITY_REMINDER;
        }
        if (!anchorMentionsForeign(scriptAnchor)) {
            lower = p.toLowerCase(Locale.ROOT);
            if (!lower.contains("china") && !lower.contains("chinese") && !lower.contains("mainland")) {
                p = p + ", mainland China setting";
            }
        }
        p = dedupeConstraintClauses(p);
        p = capWordCount(p, maxWords > 0 ? maxWords : MAX_PROMPT_WORDS);
        return p;
    }

    static List<String> extractConcreteTokens(String scriptAnchor, String visualIntent) {
        Set<String> tokens = new LinkedHashSet<>();
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        if (combined.isEmpty()) {
            return List.of();
        }
        for (String en : List.of("phone", "bank", "account", "card", "contract", "insurance", "money",
                "cash", "key", "box", "desk", "table", "window", "rain", "lawyer", "marriage", "family",
                "pawn", "shop", "scroll", "edict", "clan", "deed", "ledger", "bracelet", "ring",
                "revolution", "war", "street", "seal", "stamp", "annuity")) {
            if (combined.contains(en) || combined.contains(mapCnToEnHint(en))) {
                tokens.add(en);
            }
        }
        if (combined.matches(".*\\d+.*")) {
            tokens.add("number");
        }
        return new ArrayList<>(tokens);
    }

    private static String buildSubjectClause(String scriptAnchor, String visualIntent) {
        String scene = StrUtil.blankToDefault(visualIntent, scriptAnchor);
        scene = scene.replaceAll("[\"\"'']", "").trim();
        if (scene.length() > 100) {
            scene = scene.substring(0, 100);
        }
        String kinematics = buildActionKinematicsClause(scriptAnchor, visualIntent);
        if (StrUtil.isNotBlank(kinematics)) {
            return kinematics + ", visualizing: " + scene;
        }
        SceneType type = detectSceneType(scriptAnchor, visualIntent);
        String action = switch (type) {
            case HISTORICAL_EVENT -> "static period street with shuttered shops, fine dust drifting in "
                    + "visible sunbeam with gentle air current, buildings remain static, no people faces";
            case OBJECT_ACTION -> "hands currently placing or signing document on desk, one clear action";
            case ABSTRACT_CONCEPT -> "single prop mid-action representing the voiceover idea";
            case FAMILY_HAND -> "hands only arranging household documents, no face visible";
            case GENERAL -> "one clear in-progress action matching voiceover";
        };
        return action + ", visualizing: " + scene;
    }

    /**
     * 为「划过字样」等动作补全英文运动学描述，避免文生视频生成竖向划过。
     */
    static String buildActionKinematicsClause(String scriptAnchor, String visualIntent) {
        if (!needsDetailedActionPath(scriptAnchor, visualIntent)) {
            return "";
        }
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        if (containsAny(combined, "字样", "文字", "条款", "年金", "合同", "保单", "印刷", "打印", "标题")) {
            return "index fingertip tracing horizontally left to right just below the printed simplified Chinese "
                    + "annuity text baseline on contract page, fingertip parallel to text line not vertical top-down swipe";
        }
        if (containsAny(combined, "划过", "滑过", "掠过", "抚过", "点划")) {
            return "hand moving horizontally left to right along the flat surface plane in close-up, "
                    + "not vertical downward finger motion";
        }
        if (containsAny(combined, "点向", "指向")) {
            return "index fingertip pausing and pointing at specific line on document from the right side of text, "
                    + "tip near paper surface not floating";
        }
        return "";
    }

    static String enrichActionKinematics(String prompt, String scriptAnchor, String visualIntent) {
        if (StrUtil.isBlank(prompt) || !needsDetailedActionPath(scriptAnchor, visualIntent)) {
            return prompt;
        }
        if (hasActionPath(prompt)) {
            String lower = prompt.toLowerCase(Locale.ROOT);
            if (!lower.contains("not vertical") && !lower.contains("no vertical")
                    && VAGUE_TRACE_VERB.matcher(prompt).find()) {
                return prompt + ", not vertical top-down finger swipe across text";
            }
            return prompt;
        }
        String clause = buildActionKinematicsClause(scriptAnchor, visualIntent);
        if (StrUtil.isBlank(clause)) {
            return prompt;
        }
        return prompt + ", " + clause;
    }

    /**
     * 补全物理因果描述，避免文生视频生成物体自行移动、穿帮。
     */
    static String enrichPhysicsCausality(String prompt, String scriptAnchor, String visualIntent) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String p = prompt;
        String lower = p.toLowerCase(Locale.ROOT);
        if (hasRiskySelfMotion(p) && !hasCausalAgent(p)) {
            String fix = buildPhysicsCausalityClause(scriptAnchor, visualIntent);
            if (StrUtil.isNotBlank(fix)) {
                p = p + ", " + fix;
            }
        } else if (suggestsObjectMotion(scriptAnchor, visualIntent) && !hasCausalAgent(p)) {
            p = p + ", " + buildPhysicsCausalityClause(scriptAnchor, visualIntent);
        }
        lower = p.toLowerCase(Locale.ROOT);
        if (!lower.contains("without visible cause") && !lower.contains("autonomous movement")) {
            p = p + ", no autonomous object movement";
        }
        return p;
    }

    static String buildPhysicsCausalityClause(String scriptAnchor, String visualIntent) {
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        SceneType type = detectSceneType(scriptAnchor, visualIntent);
        if (type == SceneType.HISTORICAL_EVENT || containsAny(combined, "尘埃", "灰尘", "飘", "风", "雨")) {
            return "environmental dust or rain motion only from visible wind in sunbeam or rainfall, "
                    + "buildings and props remain static";
        }
        if (containsAny(combined, "开", "关", "门", "盒", "盖")) {
            return "hand turning handle or lifting lid in contact, door or box not opening by itself";
        }
        if (type == SceneType.OBJECT_ACTION || type == SceneType.FAMILY_HAND) {
            return "hands visibly touching and moving props on desk, all object motion from hand contact not autonomous";
        }
        return "all prop motion caused by visible hands or natural forces, no floating or sliding objects alone";
    }

    private static void appendClause(StringBuilder sb, String clause) {
        if (StrUtil.isBlank(clause)) {
            return;
        }
        if (sb.length() > PROMPT_PREFIX.length()) {
            sb.append(", ");
        }
        sb.append(clause.trim());
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static int countMatches(Pattern pattern, String text) {
        int count = 0;
        var matcher = pattern.matcher(text);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static int wordCount(String text) {
        if (StrUtil.isBlank(text)) {
            return 0;
        }
        return text.trim().split("\\s+").length;
    }

    private static String capWordCount(String text, int maxWords) {
        String[] words = text.trim().split("\\s+");
        if (words.length <= maxWords) {
            return text;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxWords; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(words[i]);
        }
        return sb.toString();
    }

    private static String mapCnToEnHint(String en) {
        return switch (en) {
            case "phone" -> "手机";
            case "bank" -> "银行";
            case "account" -> "账户";
            case "card" -> "卡";
            case "contract" -> "合同";
            case "insurance" -> "保险";
            case "money" -> "钱";
            case "cash" -> "现金";
            case "key" -> "钥匙";
            case "box" -> "盒";
            case "desk" -> "桌";
            case "table" -> "桌";
            case "window" -> "窗";
            case "rain" -> "雨";
            case "lawyer" -> "律师";
            case "marriage" -> "婚姻";
            case "family" -> "家族";
            case "pawn" -> "当铺";
            case "shop" -> "铺";
            case "scroll" -> "诏";
            case "edict" -> "旨";
            case "clan" -> "族";
            case "deed" -> "契";
            case "ledger" -> "账";
            case "bracelet" -> "镯";
            case "ring" -> "戒";
            case "revolution" -> "革命";
            case "war" -> "战";
            case "street" -> "街";
            case "seal" -> "章";
            case "stamp" -> "印";
            case "annuity" -> "年金";
            default -> "";
        };
    }

    private static String dedupeConstraintClauses(String prompt) {
        String[] parts = prompt.split(",\\s*");
        Set<String> seen = new LinkedHashSet<>();
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            String key = part.trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty() || seen.contains(key)) {
                continue;
            }
            seen.add(key);
            if (!out.isEmpty()) {
                out.append(", ");
            }
            out.append(part.trim());
        }
        return out.toString();
    }

    private static boolean anchorMentionsForeign(String anchor) {
        if (StrUtil.isBlank(anchor)) {
            return false;
        }
        String[] cnKeywords = {"外国", "海外", "欧美", "西方", "纽约", "伦敦", "巴黎", "美国", "英国",
                "日本", "韩国", "美元", "欧元", "护照", "签证", "留学", "外企", "外籍"};
        for (String kw : cnKeywords) {
            if (anchor.contains(kw)) {
                return true;
            }
        }
        String lower = anchor.toLowerCase(Locale.ROOT);
        return lower.contains("english") || lower.contains("global") || lower.contains("international")
                || lower.contains("foreign") || lower.contains("abroad") || lower.contains("western");
    }
}
