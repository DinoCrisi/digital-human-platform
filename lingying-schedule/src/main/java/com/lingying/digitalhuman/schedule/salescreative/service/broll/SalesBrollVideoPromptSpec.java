package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * 空镜 Seedance videoPrompt 项目内规范（SalesBrollVideoPromptSpec）。
 * <p>
 * 视频高阶语序：镜头运镜 → 环境层次 → 主体进行时动作 → 光影参数 → 材质细节 → 量化氛围 → 负向约束。
 * 原则：视觉编程（量化参数）、单核心动作、反摆拍、物理因果、剪词（禁抽象许愿词）。
 */
public final class SalesBrollVideoPromptSpec {

    public static final String PROMPT_PREFIX = "Vertical 9:16 documentary b-roll, ";

    /** 通用负向约束 + 空镜业务约束 */
    public static final String STANDARD_NEGATIVES =
            "no AI plastic look, no deformities, no subtitles, no watermarks, no UI overlays, "
                    + "no English signs, no gibberish text, no oversharpening, no excessive texture, "
                    + "no uniform flat lighting, no symmetrical centered composition, "
                    + "no mechanical constant-speed motion, no staged stiff posing, no collage seams, "
                    + "no human face visible, no floating props, "
                    + "no objects moving without visible cause, no self-opening doors or boxes, "
                    + "no sliding or floating documents without hand contact";

    public static final String PHYSICAL_REALISM =
            "physically plausible contact, every motion has visible cause "
                    + "(hands on props, pen on paper, wind in sunbeam for dust, gravity for falling items), "
                    + "no telekinesis, no props opening or sliding by themselves, "
                    + "pen must touch paper with visible ink or use blank page seal close-up blurred text, "
                    + "finger trace on text moves horizontally below baseline not vertical top-down swipe";

    /** 反摆拍：不完美开局 + 非匀速运镜 */
    public static final String ANTI_STAGED_SUFFIX =
            "slight foreground occlusion at frame start, subject off rule-of-thirds not dead center, "
                    + "camera motion with slow-fast rhythm not constant speed, subtle handheld breathing";

    /** 实拍质感：颗粒、暗角、动态模糊倾向 */
    public static final String FILM_REALISM_SUFFIX =
            "subtle film grain, soft natural vignette, motion blur matching hand speed not oversharp freeze";

    public static final String FIELD_MOOD_TONE = "moodTone";

    private SalesBrollVideoPromptSpec() {
    }

    /**
     * 按项目规范视频高阶语序组装英文 prompt（供 Seedance 2~3 秒竖屏）。
     */
    public static String assembleVideoPrompt(String cameraMovement, String environmentLayers,
                                             String subjectAction, String lighting,
                                             String materialDetail, String moodTone, String negatives) {
        StringBuilder sb = new StringBuilder(PROMPT_PREFIX);
        appendClause(sb, cameraMovement);
        appendClause(sb, environmentLayers);
        appendClause(sb, ensurePresentTense(subjectAction));
        appendClause(sb, lighting);
        appendClause(sb, materialDetail);
        appendClause(sb, quantifiedMood(moodTone));
        String neg = StrUtil.blankToDefault(negatives, STANDARD_NEGATIVES);
        appendClause(sb, neg);
        return sb.toString().replaceAll(",\\s*$", "");
    }

    /** 从 LLM 返回的 shotBrief JSON 节点组装（兼容旧字段 lensMovement / 新字段 cameraMovement）。 */
    public static String assembleFromShotBriefNode(JsonNode brief) {
        if (brief == null || brief.isNull()) {
            return "";
        }
        String camera = firstNonBlank(
                brief.path("cameraMovement").asText(""),
                brief.path("lensMovement").asText(""));
        return assembleVideoPrompt(
                camera,
                brief.path("environmentLayers").asText(""),
                brief.path("subjectAction").asText(""),
                brief.path("lighting").asText(""),
                brief.path("materialDetail").asText(""),
                brief.path(FIELD_MOOD_TONE).asText(""),
                brief.path("negatives").asText(""));
    }

    /** 阶段二 LLM system prompt（structured-v2，自包含规范）。 */
    public static String buildStructuredSystemPrompt() {
        return """
                你是 Seedance 2.0 空镜分镜师。按以下视觉编程规范撰写 2~3 秒竖屏英文 videoPrompt，禁止许愿式抽象词。
                
                ## 核心原则
                1. 剪词：禁止 beautiful/stunning/emotional/cinematic mood/8K/masterpiece/氛围感/高级感 等空词；用可量化参数替代
                2. 视频高阶语序（videoPrompt 正文顺序，严格）：
                   镜头运镜(cameraMovement) → 环境层次(environmentLayers) → 主体进行时动作(subjectAction)
                   → 光影(lighting) → 材质细节(materialDetail) → 量化氛围(moodTone，放末尾) → 负向约束(negatives)
                3. 单核心动作：每条 ONE in-progress action，2~3 秒内可完成；禁止 then/after/接着 叙事链
                4. 时间补偿：动作用现在进行时（currently / in the act of / mid-action），不用 will/about to
                5. 反摆拍：首帧可有前景遮挡、构图略偏三分法；运镜 slow push-in / slow pan + slight handheld breathing，禁止匀速机械运动
                6. 默认 mainland China 中式场景；无正脸；历史/灾难类 anchor 拍事件环境本身，禁止无关象征道具
                7. 遵循每条 suggestedShotSize、suggestedLighting、suggestedMood（译成英文参数）
                
                ## 光影（写入 lighting）
                - 明确光源方向 + 明暗占比（如 45-degree side key, 70%% shadow 30%% highlight）+ 色温（warm 3200K / cool 5600K）
                - 体积光须写介质：dust/fog/mist in visible sunbeam or window light, not random floating chaos
                - 写二次反光：warm wall bounce on prop edge, desk surface reflection
                
                ## 镜头（写入 cameraMovement）
                - 景别+焦段+运镜：如 85mm close-up, slow push-in with slight handheld breathing, off-center framing
                - 低角度/前景遮挡：blurred foreground edge or door frame partial occlusion
                - 空间纵深：diagonal lines receding, near-dense far-sparse depth layers
                
                ## 物理因果（写入 subjectAction 与 negatives）
                - 所有运动须有因：visible hands, pen on paper, wind, gravity, hand on door handle
                - 禁止：objects sliding/floating/opening by themselves
                - 指尖划字：horizontal left-to-right just below text baseline, not vertical swipe
                
                ## shotBrief 字段（每条必填，英文）
                - cameraMovement: 景别+焦段+运镜+构图倾向（含反摆拍参数）
                - environmentLayers: 前景虚化遮挡+中景主体+远景层次+空间因果
                - subjectAction: 主体+一个进行时核心动作（含方向/轨迹/接触点）
                - lighting: 光源方向+明暗比+色温+体积光/反光
                - materialDetail: 材质（matte paper, worn wood）+ subtle film grain + soft vignette hint
                - moodTone: 量化氛围（如 low saturation calm documentary tone），禁止 abstract mood words
                - negatives: 含标准画质约束 + 物理因果禁止项
                
                ## 纸面文字
                - 要么正确简体中文可读，要么 blank page / red seal close-up / blurred text
                
                ## videoPrompt 组装
                - 55~90 English words，按上述语序从 shotBrief 拼接
                - 以 "Vertical 9:16 documentary b-roll," 开头
                - 必须覆盖 visualIntent 中所有可见名词与动作
                
                ## 输出 JSON（无 markdown）
                {"prompts":[{"shotId":"broll-1","shotBrief":{...},"videoPrompt":"..."}]}
                """;
    }

    /** 阶段二 LLM legacy system prompt。 */
    public static String buildLegacySystemPrompt() {
        return """
                你是 Seedance 2.0 空镜分镜师。根据选段撰写英文 videoPrompt（2~3 秒竖屏）。
                语序：镜头运镜 → 环境 → 主体进行时动作 → 光影 → 材质 → 量化氛围 → 负向约束。
                - 55~100 words, start with "Vertical 9:16 documentary b-roll,"
                - 禁止 beautiful/stunning/emotional 等空词；用 85mm、45-degree side key 等量化词
                - 单核心动作、 slight handheld breathing、前景虚化遮挡
                - 物体运动须有因果（hand/wind/gravity），禁止 props moving by themselves
                - 默认 mainland China, no human face, no subtitles
                - 仅输出 JSON：{"prompts":[{"shotId":"...","videoPrompt":"..."}]}
                """;
    }

    /** 阶段一选段：visualIntent 须含量化五维倾向。 */
    public static String selectionVisualIntentHint() {
        return """
                visualIntent 须用可拍摄量化描述，包含：主体+进行时动作+景别倾向+光线方向+环境层次；
                禁止「很有氛围/高级感/电影感」等抽象词；动作须写清方向与接触点（见动作运动学）。""";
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

    private static String ensurePresentTense(String subjectAction) {
        if (StrUtil.isBlank(subjectAction)) {
            return subjectAction;
        }
        String lower = subjectAction.toLowerCase();
        if (lower.contains("currently") || lower.contains("in the act of")
                || lower.contains("mid-action") || lower.contains(" is ")
                || lower.contains(" are ") || lower.contains("ing ")) {
            return subjectAction.trim();
        }
        return "currently " + subjectAction.trim();
    }

    /** 抽象氛围词量化为视觉参数 */
    private static String quantifiedMood(String moodTone) {
        if (StrUtil.isNotBlank(moodTone)) {
            return moodTone.trim();
        }
        return "low saturation documentary tone, restrained contrast, calm factual mood not stylized fantasy";
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (StrUtil.isNotBlank(v)) {
                return v.trim();
            }
        }
        return "";
    }
}
