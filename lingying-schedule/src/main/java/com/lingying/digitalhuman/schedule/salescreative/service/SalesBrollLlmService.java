package com.lingying.digitalhuman.schedule.salescreative.service;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollPromptProperties;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollSeedance2Properties;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollPlanFields;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollSelectionValidator;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollTimelineAligner;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollVideoPromptRefiner;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollVideoPromptSpec;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollVisualIntentAssembler;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollVisualIntentRefiner;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 销售创作台空镜规划：两阶段豆包 LLM（选段 → 提示词），规划阶段不估算插入帧/时间轴。
 */
@Slf4j
@Service
public class SalesBrollLlmService {

    @Value("${llm.doubao.api-key:}")
    private String apiKey;

    @Value("${llm.doubao.model:doubao-seed-2-0-pro-260215}")
    private String model;

    @Value("${llm.doubao.endpoint:https://ark.cn-beijing.volces.com/api/v3/chat/completions}")
    private String endpoint;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Resource
    private SalesBrollSeedance2Properties seedance2Properties;

    @Resource
    private SalesBrollPromptProperties promptProperties;

    private int absoluteMaxBrollShots() {
        return seedance2Properties.getMaxBrollShotsPerBatch();
    }

    public JsonNode planBrollFromScript(String scriptText) {
        if (StrUtil.isBlank(scriptText)) {
            throw new IllegalArgumentException("口播文案为空");
        }
        String normalized = scriptText.trim();
        try {
            ObjectNode plan = selectBrollSegmentsWithLlm(normalized);
            validateAndNormalizeSelection(plan, normalized);
            refineWeakVisualIntentsWithLlm(plan, normalized);
            generateVideoPromptsWithLlm(plan, normalized);
            log.info("========== [销售创作台·空镜] LLM 规划完成 v2.2 ==========");
            log.info("{}", objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(plan));
            return plan;
        } catch (Exception e) {
            log.error("[销售创作台·空镜] LLM 规划失败，使用兜底规划", e);
            ObjectNode fallback = buildFallbackPlan(normalized);
            try {
                log.info("{}", objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(fallback));
            } catch (Exception ignored) {
                log.info("fallback plan: {}", fallback);
            }
            return fallback;
        }
    }

    /** 阶段一：理解全文意图，选取最适合做空镜的文案片段（不写 videoPrompt、不估算时间轴/帧）。 */
    private ObjectNode selectBrollSegmentsWithLlm(String scriptText) throws Exception {
        if (StrUtil.isBlank(apiKey)) {
            return buildFallbackPlan(scriptText);
        }

        int absoluteMax = absoluteMaxBrollShots();
        SalesBrollTimelineAligner.BrollShotCountPlan countPlan =
                SalesBrollTimelineAligner.planBrollShotCount(scriptText);
        int targetShotCount = countPlan.recommendedShotCount();
        if (absoluteMax > 0) {
            targetShotCount = Math.min(targetShotCount, absoluteMax);
        }
        String capHint = absoluteMax > 0
                ? "系统硬性上限为 " + absoluteMax + " 条，不得超过。"
                : "空镜条数须接近系统预算，无额外硬性上限。";
        String countHint = """
                系统已根据口播估算成片约 %.1f 秒；空镜插入总时长目标约 %.1f 秒（约占成片 35%%，单条 2~3 秒由系统按 anchor 长度决定）。
                请规划 %d 条 brollShots（允许 ±1 条偏差；时间轴最多可容纳约 %d 条；相邻空镜成片间隔至少 %.0f 秒）。
                """.formatted(
                countPlan.estimatedVideoSec(),
                countPlan.targetBrollTotalSec(),
                targetShotCount,
                countPlan.maxFitOnTimeline(),
                SalesBrollTimelineAligner.MIN_BROLL_GAP_SEC);

        String system = """
                你是资深短视频剪辑导演。根据口播全文理解主题意图，选取最适合用空镜(B-roll)表现的若干段原文。
                
                ## 任务
                1. 通读口播，用 scriptSummary / scriptIntent 概括全文主题与表达意图。
                2. 空镜条数预算（须严格遵守）：
                   %s
                   %s
                3. 每条 brollShots 必须包含：
                   - shotId: broll-1, broll-2...
                   - scriptAnchor: 口播原文逐字摘录（宜短、宜具体，必须是可被拍成画面的句子/分句）
                   - intentBrief（结构化视觉意图，系统会组装为 visualIntent）：
                     * subject: 画面主体（落实 anchor 字面核心名词/事件）
                     * action: 进行时动作（含方向、轨迹、接触点）
                     * shotSize: 景别焦段（如「中景 50mm 慢推」）
                     * lighting: 光线量化（如「45 度侧光、暖 3200K」）
                     * environment: 环境层次（前景/中景/背景）
                     * mood: 量化氛围（禁止抽象空词）
                     * physicsNote: 物理因果说明（谁导致物体动）
                     * literalBinding: 字符串数组，anchor 中必须出现在画面的词
                   - visualIntent: 可由 intentBrief 概括的中文分镜意图（宜与 intentBrief 一致）
                   - suggestedShotSize: 景别与焦段倾向（中文，如「中景 50mm 慢推，略偏三分法构图」）
                   - suggestedLighting: 光线方向与明暗倾向（中文，如「45 度侧光、70%% 暗部 30%% 亮部、暖 3200K」）
                   - suggestedMood: 量化氛围倾向（中文，如「低饱和纪实色调、克制对比」；禁止「很有氛围/高级感」等抽象词）
                   - sceneType: 场景类型枚举 HISTORICAL_EVENT / OBJECT_ACTION / ABSTRACT_CONCEPT / FAMILY_HAND / GENERAL
                   - selectionReason: 中文说明为何此句适合空镜、与全文意图如何契合
                4. **禁止选片头语句**：口播开头前 %.1f 秒对应内容、以及首个分句/首句，一律不得作为 scriptAnchor；从第 2 个分句之后、且远离片头的句子开始选取。
                5. 避开片尾 CTA；优先选含具体名词、动作、场景、数据的句子。
                6. visualIntent 须符合物理常识与可拍摄性（见下方「画面合理性」），并尽量包含：主体+**可拍摄的细粒度进行时动作**+景别倾向+光线方向+环境层次（中文，禁止「很有氛围/电影感/高级感」等抽象词，改写为低饱和、侧光、前景虚化等量化描述）。
                6a. **动作必须写清运动学细节**（见「动作运动学」）：禁止只写「划过/抚过/点向」等动词而不说明方向、轨迹与相对位置；例：「指尖在「终身年金」四字**下方**、**从左向右**平行划过文字下缘」而非仅「指尖划过终身年金字样」。
                7. 相邻空镜在成片时间轴上至少间隔 %.0f 秒，且口播分句序号至少相隔 %d（宜选位置相距较远的句子，避免时间轴挤爆）；禁止对口播中相邻或近邻分句各选一条。
                8. 禁止输出 videoPrompt、startSec、endSec、insertStartFrame、insertEndFrame、segments 等时间轴字段。
                
                ## 语义绑定（visualIntent 必须落实 anchor 字面核心）
                - visualIntent 必须可视化 anchor 中最具画面感的核心名词/事件，禁止用无关象征物替代。
                - 例：anchor「结果赶上辛亥革命战乱，商路全断」→ 应拍 1910s 动荡街景/商铺关门/断商路环境，禁止只拍「撕地图」等与「战乱」无关的象征画面。
                - 历史/战争/灾难/破产等事件类 anchor，必须拍事件或环境本身，而非隐喻道具。
                
                ## 画面合理性（选段与 visualIntent 必须遵守）
                - 动作合理：人物/手部/物体互动符合物理规律，禁止悬空、穿模、违背重力或与道具无关的夸张动作。
                - **物理因果（防穿帮）**：任何会动的物体必须有**可见原因**——人手触碰、笔接触纸面、风吹、重力下落、门把手被拧动等；禁止「合同/纸张/钥匙/盒子/门在自己没有任何接触的情况下自行移动、打开、飘起、旋转」。
                - 环境类微动（尘埃、窗帘、雨丝）须写明动力来源（如「光束中微尘受气流飘动」「窗外雨落」），禁止无来源的乱飘。
                - 写字合理：若涉及书写，必须笔锋接触纸面、有墨迹/笔画生成过程；禁止「笔在动却没有任何字出现」或空中乱划。
                - 纸面/证书/合同/牌匾等若需出现文字：文字内容须与 anchor 语义一致、简体中文、字形正确可读；若难以保证文字正确，visualIntent 应改为「特写笔锋落笔瞬间」「纸张背面/空白页」「印章/red seal 特写而正文虚焦」等规避乱码画面的拍法。
                - 优先选择 AI 视频易拍稳的动作：递物、摆放、打开盒子、翻阅空白页、手部特写操作道具等；慎选必须大量清晰小字才能成立的镜头。
                
                ## 动作运动学（visualIntent 硬性要求，避免文生视频乱向运动）
                - 凡涉及手/指尖/笔与物体接触的动作，须写明：**接触部位** + **运动方向**（左→右/右→左/自下而上等）+ **相对参照物位置**（在文字下方/沿桌面边缘/贴着纸面等）。
                - 「划过/滑过/掠过/抚过/点划」类：默认禁止被理解成**自上而下**竖向划过；须在 visualIntent 写明**沿文字下缘或物体表面水平方向**运动（如「在字样正下方从左向右划过」）。
                - 「指尖点向/指向」：写明指尖停在何处、与文字或图标的空间关系（下方/右侧/旁侧），禁止悬空乱指。
                - 「翻页/开盖/递物」：写明哪只手、从哪一侧、向哪个方向打开或递交。
                
                ## 输出 JSON（仅此结构，无 markdown）
                {
                  "version": "2.1",
                  "scriptSummary": "一句话概括",
                  "scriptIntent": "全文表达意图与情绪",
                  "brollShots": [
                    {
                      "shotId": "broll-1",
                      "scriptAnchor": "口播原文摘录",
                      "intentBrief": {
                        "subject": "画面主体",
                        "action": "进行时动作",
                        "shotSize": "景别焦段",
                        "lighting": "光线",
                        "environment": "环境层次",
                        "mood": "量化氛围",
                        "physicsNote": "物理因果",
                        "literalBinding": ["核心词1", "核心词2"]
                      },
                      "visualIntent": "中文分镜意图（与 intentBrief 一致）",
                      "suggestedShotSize": "景别焦段倾向",
                      "suggestedLighting": "光线倾向",
                      "suggestedMood": "量化氛围倾向",
                      "sceneType": "GENERAL",
                      "selectionReason": "为何选此句"
                    }
                  ]
                }
                """.formatted(countHint, capHint,
                SalesBrollTimelineAligner.HOOK_TAIL_RESERVE_SEC,
                SalesBrollTimelineAligner.MIN_BROLL_GAP_SEC,
                SalesBrollSelectionValidator.MIN_PLANNING_CLAUSE_INDEX_GAP);

        String user = """
                请为以下口播规划空镜选段（仅选段，不写英文提示词、不估算插入时间）：
                
                【口播全文】
                %s
                """.formatted(scriptText);

        String content = chatCompletion(system, user, 0.28, 6000);
        JsonNode parsed = parsePlanJson(content);
        if (!(parsed instanceof ObjectNode root)) {
            throw new IllegalStateException("选段规划 JSON 非对象");
        }
        root.put("version", "2.2");
        return root;
    }

    /**
     * P2：对仍含弱意图的条目批量 LLM 微调 visualIntent / intentBrief（不改 scriptAnchor）。
     */
    private void refineWeakVisualIntentsWithLlm(ObjectNode plan, String scriptText) throws Exception {
        if (promptProperties == null || !promptProperties.isVisualIntentLlmRefineEnabled()
                || StrUtil.isBlank(apiKey)) {
            log.debug("[销售创作台·空镜] 跳过 P2 视觉意图 LLM 微调: apiKeyEmpty={}, refineEnabled={}",
                    StrUtil.isBlank(apiKey),
                    promptProperties != null && promptProperties.isVisualIntentLlmRefineEnabled());
            return;
        }
        JsonNode shots = plan.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray) || shotArray.isEmpty()) {
            return;
        }
        ArrayNode needsRefine = objectMapper.createArrayNode();
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            String anchor = shotObj.path("scriptAnchor").asText("");
            String visual = shotObj.path("visualIntent").asText("");
            if (SalesBrollVisualIntentRefiner.shouldLlmRefine(anchor, visual, shotObj)) {
                ObjectNode item = objectMapper.createObjectNode();
                item.put("shotId", shotObj.path("shotId").asText(""));
                item.put("scriptAnchor", anchor);
                item.put("visualIntent", visual);
                item.put("sceneType", shotObj.path(SalesBrollVideoPromptRefiner.FIELD_SCENE_TYPE).asText(""));
                if (shotObj.has(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF)) {
                    item.set(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF,
                            shotObj.get(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF));
                }
                item.put("weakReasons", String.join(",", SalesBrollVisualIntentRefiner.weakIntentReasons(anchor, visual)));
                needsRefine.add(item);
            }
        }
        if (needsRefine.isEmpty()) {
            return;
        }
        log.info("[销售创作台·空镜] P2 视觉意图微调 {} 条", needsRefine.size());

        String system = """
                你是短视频空镜分镜导演。仅根据口播 anchor 改写各条的 intentBrief 与 visualIntent。
                硬性要求：
                - 禁止修改 scriptAnchor
                - visualIntent 必须落实 anchor 字面核心，禁止撕地图/碎玻璃等无关象征物替代历史/战争/灾难事件
                - 动作须写清方向（左→右/水平）、接触点、相对位置
                - 含合同/证书/保单时：改空白页、印章特写或正文虚焦，避免乱码小字
                - intentBrief 各字段齐全；literalBinding 须覆盖 anchor 核心名词
                - visualIntent 用中文分号串联：主体/动作/景别/光线/环境/氛围/物理约束
                
                输出 JSON（无 markdown）：
                {"refined":[{"shotId":"broll-1","intentBrief":{...},"visualIntent":"..."}]}
                """;
        String user = """
                【口播全文】
                %s
                
                【全文摘要】%s
                【全文意图】%s
                
                请改写以下弱意图条目：
                %s
                """.formatted(scriptText,
                plan.path("scriptSummary").asText(""),
                plan.path("scriptIntent").asText(""),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(needsRefine));

        String content = chatCompletion(system, user, 0.15, 5000);
        JsonNode parsed = parsePlanJson(content);
        JsonNode refined = parsed.path("refined");
        if (!refined.isArray()) {
            log.warn("[销售创作台·空镜] P2 视觉意图微调返回格式异常");
            return;
        }
        Map<String, JsonNode> byShotId = new HashMap<>();
        for (JsonNode node : refined) {
            String shotId = node.path("shotId").asText("");
            if (StrUtil.isNotBlank(shotId)) {
                byShotId.put(shotId, node);
            }
        }
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            String shotId = shotObj.path("shotId").asText("");
            JsonNode refinedNode = byShotId.get(shotId);
            if (refinedNode == null) {
                continue;
            }
            if (refinedNode.has(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF)
                    && refinedNode.get(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF) instanceof ObjectNode brief) {
                SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shotObj, brief,
                        shotObj.path("scriptAnchor").asText(""));
            } else if (StrUtil.isNotBlank(refinedNode.path("visualIntent").asText(""))) {
                shotObj.put("visualIntent", refinedNode.path("visualIntent").asText(""));
            }
            String anchor = shotObj.path("scriptAnchor").asText("");
            String visual = SalesBrollVisualIntentRefiner.normalizeAndRepair(
                    anchor, shotObj.path("visualIntent").asText(""), shotObj);
            shotObj.put("visualIntent", visual);
            shotObj.put("visualIntentRefinedByLlm", true);
        }
    }

    /** 阶段二：结合全文意图与各段 anchor，生成详细 Seedance 英文 videoPrompt。 */
    private void generateVideoPromptsWithLlm(ObjectNode plan, String scriptText) throws Exception {
        if (StrUtil.isBlank(apiKey)) {
            fillPromptsWithTemplate(plan);
            return;
        }
        JsonNode shots = plan.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray) || shotArray.isEmpty()) {
            return;
        }

        String summary = plan.path("scriptSummary").asText("");
        String intent = plan.path("scriptIntent").asText("");
        ArrayNode batch = objectMapper.createArrayNode();
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            String anchor = shotObj.path("scriptAnchor").asText("");
            String visual = shotObj.path("visualIntent").asText("");
            ObjectNode item = objectMapper.createObjectNode();
            item.put("shotId", shotObj.path("shotId").asText("broll"));
            item.put("scriptAnchor", anchor);
            item.put("visualIntent", visual);
            item.put("selectionReason", shotObj.path("selectionReason").asText(""));
            item.put("suggestedShotSize", shotObj.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_SHOT_SIZE).asText(""));
            item.put("suggestedLighting", shotObj.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_LIGHTING).asText(""));
            item.put("suggestedMood", shotObj.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_MOOD).asText(""));
            item.put("sceneType", shotObj.path(SalesBrollVideoPromptRefiner.FIELD_SCENE_TYPE).asText(""));
            item.put("shotBriefHints", SalesBrollVideoPromptRefiner.buildShotBriefHints(anchor, visual));
            batch.add(item);
        }

        String system = buildVideoPromptSystemPrompt();

        String user = """
                【口播全文】
                %s
                
                【全文摘要】%s
                【全文意图】%s
                【promptProfile】%s
                
                请为每条空镜选段：先填 shotBrief 七维字段，再按 SalesBrollVideoPromptSpec 视频语序组装 videoPrompt。
                必须遵循各条 suggestedShotSize、suggestedLighting、suggestedMood。
                shotBrief 语序：cameraMovement → environmentLayers → subjectAction(进行时) → lighting → materialDetail → moodTone → negatives。
                涉及写字/证书/合同/账册时：要么写明正确简体字，要么改 blank page / seal / blurred text。
                subjectAction 必须把动作写到位：方向(left-to-right/right-to-left)、轨迹(along/under/below)、接触点(fingertip/pen tip)；
                若 visualIntent 含「划过字样/指尖点向文字」，禁止只写 trace/swipe across text，须写清 horizontal left-to-right just below the text baseline，禁止 vertical top-down finger swipe。
                物理因果：subjectAction 必须写清「谁/什么导致物体动」；禁止 document slides / paper floats / box opens by itself；环境微粒须写 wind/sunbeam/gravity cause。
                反摆拍：cameraMovement 含 slight handheld breathing、off-center framing、前景遮挡；禁止匀速机械运镜。
                
                %s
                """.formatted(scriptText, summary, intent, promptProperties.getProfile(),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(batch));

        String content = chatCompletion(system, user, 0.22, 9000);
        JsonNode refined = parsePlanJson(content);
        JsonNode prompts = refined.path("prompts");
        if (!prompts.isArray()) {
            log.warn("[销售创作台·空镜] 提示词生成返回格式异常，使用模板兜底");
            fillPromptsWithTemplate(plan);
            return;
        }

        Map<String, JsonNode> promptNodesByShotId = new HashMap<>();
        for (JsonNode p : prompts) {
            String shotId = p.path("shotId").asText("");
            if (StrUtil.isNotBlank(shotId)) {
                promptNodesByShotId.put(shotId, p);
            }
        }

        int updated = 0;
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            String shotId = shotObj.path("shotId").asText("");
            String anchor = shotObj.path("scriptAnchor").asText("");
            String visual = shotObj.path("visualIntent").asText("");
            JsonNode pNode = promptNodesByShotId.get(shotId);

            String prompt = resolveVideoPrompt(pNode, shotObj, anchor, visual);
            SalesBrollPlanFields.writeVideoPrompt(shotObj, prompt);
            if (pNode != null && pNode.has("shotBrief")) {
                shotObj.set("shotBrief", pNode.get("shotBrief"));
            }
            shotObj.put("durationSec", SalesBrollTimelineAligner.brollDurationSecondsForAnchor(
                    shotObj.path("scriptAnchor").asText("")));
            updated++;
        }
        log.info("[销售创作台·空镜] 提示词生成完成，更新 {} / {} 条", updated, shotArray.size());
    }

    private String buildVideoPromptSystemPrompt() {
        if (promptProperties != null && !promptProperties.isStructuredV2()) {
            return SalesBrollVideoPromptSpec.buildLegacySystemPrompt();
        }
        return SalesBrollVideoPromptSpec.buildStructuredSystemPrompt();
    }

    private String resolveVideoPrompt(JsonNode pNode, ObjectNode shotObj, String anchor, String visual) {
        int maxWords = promptProperties != null && promptProperties.getMaxWords() > 0
                ? promptProperties.getMaxWords() : 120;
        List<String> blocked = promptProperties != null ? promptProperties.getBlockedPhrases() : List.of();
        boolean structured = promptProperties == null || promptProperties.isStructuredV2();

        // P3：shotBrief 与 visualIntent 不一致时反写 intentBrief / visualIntent
        if (structured && pNode != null && pNode.has("shotBrief") && shotObj != null) {
            JsonNode shotBrief = pNode.get("shotBrief");
            List<String> consistencyIssues =
                    SalesBrollVisualIntentRefiner.shotBriefConsistencyIssues(anchor, visual, shotBrief);
            if (!consistencyIssues.isEmpty()) {
                SalesBrollVisualIntentAssembler.syncFromShotBrief(shotObj, shotBrief, anchor);
                visual = shotObj.path("visualIntent").asText(visual);
                log.warn("[销售创作台·空镜] P3 shotBrief 闭环同步 shotId={} issues={}",
                        shotObj.path("shotId").asText("?"), consistencyIssues);
            }
        }

        String prompt = "";
        if (pNode != null) {
            prompt = pNode.path("videoPrompt").asText("").trim();
            if (structured && StrUtil.isBlank(prompt) && pNode.has("shotBrief")) {
                prompt = SalesBrollVideoPromptRefiner.assembleFromShotBriefNode(pNode.get("shotBrief"));
            }
        }
        if (StrUtil.isNotBlank(prompt)) {
            prompt = SalesBrollVideoPromptRefiner.polish(prompt, anchor, visual, maxWords);
        }

        boolean weak = structured
                ? SalesBrollVideoPromptRefiner.isWeakPrompt(prompt, anchor, visual, maxWords, blocked)
                : SalesBrollVideoPromptRefiner.isWeakPromptLegacy(prompt, anchor, visual);

        if (StrUtil.isBlank(prompt) || weak) {
            if (structured && pNode != null && pNode.has("shotBrief")) {
                String assembled = SalesBrollVideoPromptRefiner.assembleFromShotBriefNode(pNode.get("shotBrief"));
                assembled = SalesBrollVideoPromptRefiner.polish(assembled, anchor, visual, maxWords);
                boolean assembledWeak = SalesBrollVideoPromptRefiner.isWeakPrompt(
                        assembled, anchor, visual, maxWords, blocked);
                if (StrUtil.isNotBlank(assembled) && !assembledWeak) {
                    logPromptResolution(pNode.path("shotId").asText("?"), anchor, "reassembled_from_shotBrief", assembled, List.of());
                    return assembled;
                }
            }
            String fallback = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visual);
            fallback = SalesBrollVideoPromptRefiner.polish(fallback, anchor, visual, maxWords);
            logPromptResolution(pNode != null ? pNode.path("shotId").asText("?") : "?",
                    anchor, "structured_template_fallback", fallback,
                    SalesBrollVideoPromptRefiner.weakPromptReasons(prompt, anchor, visual, maxWords, blocked));
            return fallback;
        }

        if (SalesBrollVideoPromptRefiner.containsBlockedPhrase(prompt, blocked)) {
            String fallback = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visual);
            logPromptResolution(pNode != null ? pNode.path("shotId").asText("?") : "?",
                    anchor, "blocked_phrase_fallback", fallback, List.of("blocked_phrase"));
            return SalesBrollVideoPromptRefiner.polish(fallback, anchor, visual, maxWords);
        }

        logPromptResolution(pNode != null ? pNode.path("shotId").asText("?") : "?",
                anchor, "llm_ok", prompt, List.of());
        return prompt;
    }

    private void logPromptResolution(String shotId, String anchor, String source, String prompt, List<String> reasons) {
        if (promptProperties != null && !promptProperties.isLogWeakPrompts() && "llm_ok".equals(source)) {
            return;
        }
        if ("llm_ok".equals(source)) {
            log.debug("[销售创作台·空镜提示词] profile={} shotId={} source={} words={}",
                    promptProperties != null ? promptProperties.getProfile() : "structured-v2",
                    shotId, source, prompt.split("\\s+").length);
            return;
        }
        log.warn("[销售创作台·空镜提示词] profile={} shotId={} source={} reasons={} anchor={} promptExcerpt={}",
                promptProperties != null ? promptProperties.getProfile() : "structured-v2",
                shotId, source, reasons, abbreviateAnchor(anchor), abbreviatePrompt(prompt));
    }

    private static String abbreviateAnchor(String s) {
        return s == null || s.length() <= 40 ? s : s.substring(0, 40) + "...";
    }

    private static String abbreviatePrompt(String s) {
        return s == null || s.length() <= 120 ? s : s.substring(0, 120) + "...";
    }

    private void validateAndNormalizeSelection(ObjectNode root, String scriptText) {
        JsonNode shots = root.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray) || shotArray.isEmpty()) {
            throw new IllegalStateException("选段规划无 brollShots");
        }

        SalesBrollTimelineAligner.BrollShotCountPlan countPlan =
                SalesBrollTimelineAligner.planBrollShotCount(scriptText);
        int densityCap = countPlan.maxFitOnTimeline();
        int targetShotCount = Math.min(countPlan.recommendedShotCount(), densityCap);
        int absoluteMax = absoluteMaxBrollShots();
        if (absoluteMax > 0) {
            targetShotCount = Math.min(targetShotCount, absoluteMax);
        }
        root.put("estimatedTotalSec", countPlan.estimatedVideoSec());
        root.put("targetBrollTotalSec", countPlan.targetBrollTotalSec());
        root.put("targetBrollShotCount", targetShotCount);
        root.put("maxFitOnTimeline", densityCap);

        ArrayNode trimmed = objectMapper.createArrayNode();
        int count = 0;
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            if (absoluteMax > 0 && count >= absoluteMax) {
                log.warn("[销售创作台·空镜] 规划空镜 {} 条超过绝对上限 {}，已截断", shotArray.size(), absoluteMax);
                break;
            }

            if (StrUtil.isBlank(shotObj.path("scriptAnchor").asText())) {
                shotObj.put("scriptAnchor", extractScriptAnchorFallback(scriptText, count));
            }
            if (StrUtil.isBlank(shotObj.path("visualIntent").asText())) {
                shotObj.put("visualIntent", "将口播「" + shotObj.path("scriptAnchor").asText("") + "」拍成纪实空镜");
            }
            if (StrUtil.isBlank(shotObj.path("shotId").asText())) {
                shotObj.put("shotId", "broll-" + (count + 1));
            }

            String anchor = shotObj.path("scriptAnchor").asText("");
            if (!scriptText.contains(anchor.trim()) && anchor.length() > 4) {
                log.warn("[销售创作台·空镜] scriptAnchor 未在口播原文中精确匹配，shotId={} anchor={}",
                        shotObj.path("shotId").asText("?"), anchor);
            }

            trimmed.add(shotObj);
            count++;
        }

        ArrayNode spaced = SalesBrollSelectionValidator.filterPlanningAnchors(
                trimmed, scriptText, countPlan.estimatedVideoSec());
        spaced = SalesBrollSelectionValidator.trimShotsToTargetCount(spaced, targetShotCount, scriptText);
        if (spaced.size() > densityCap) {
            log.warn("[销售创作台·空镜] 时间轴密度上限 {} 条，从 {} 条截断", densityCap, spaced.size());
            spaced = SalesBrollSelectionValidator.trimShotsToTargetCount(spaced, densityCap, scriptText);
        }
        if (spaced.size() < targetShotCount) {
            log.warn("[销售创作台·空镜] LLM 规划 {} 条，过滤后 {} 条，低于目标 {} 条（估算成片 {}s，空镜目标 {}s）",
                    trimmed.size(), spaced.size(), targetShotCount,
                    String.format("%.1f", countPlan.estimatedVideoSec()),
                    String.format("%.1f", countPlan.targetBrollTotalSec()));
        }
        for (int i = 0; i < spaced.size(); i++) {
            if (spaced.get(i) instanceof ObjectNode shotObj) {
                String anchor = shotObj.path("scriptAnchor").asText("");
                if (shotObj.get(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF) instanceof ObjectNode brief) {
                    SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shotObj, brief, anchor);
                } else {
                    SalesBrollVisualIntentAssembler.ensureIntentBrief(shotObj, anchor);
                    SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shotObj,
                            (ObjectNode) shotObj.get(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF), anchor);
                }
                String visual = SalesBrollSelectionValidator.repairVisualIntentIfNeeded(anchor,
                        shotObj.path("visualIntent").asText(""), shotObj);
                shotObj.put("visualIntent", visual);
                SalesBrollVideoPromptRefiner.fillDefaultPlanningHints(shotObj, anchor, visual);
            }
        }
        if (spaced.isEmpty()) {
            throw new IllegalStateException("选段规划过滤后无有效 brollShots");
        }
        root.set("brollShots", spaced);
        root.put("version", "2.2");
    }

    private void fillPromptsWithTemplate(ObjectNode plan) {
        JsonNode shots = plan.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray)) {
            return;
        }
        for (JsonNode shot : shotArray) {
            if (shot instanceof ObjectNode shotObj) {
                String anchor = shotObj.path("scriptAnchor").asText("");
                String visual = shotObj.path("visualIntent").asText("");
                SalesBrollVideoPromptRefiner.fillDefaultPlanningHints(shotObj, anchor, visual);
                String prompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visual);
                SalesBrollPlanFields.writeVideoPrompt(shotObj, prompt);
                shotObj.put("durationSec", SalesBrollTimelineAligner.brollDurationSecondsForAnchor(
                    shotObj.path("scriptAnchor").asText("")));
            }
        }
    }

    private ObjectNode buildFallbackPlan(String scriptText) {
        SalesBrollTimelineAligner.BrollShotCountPlan countPlan =
                SalesBrollTimelineAligner.planBrollShotCount(scriptText);
        int shotCount = Math.min(countPlan.recommendedShotCount(), countPlan.maxFitOnTimeline());
        int cap = absoluteMaxBrollShots();
        if (cap > 0) {
            shotCount = Math.min(shotCount, cap);
        }
        if (shotCount <= 0) {
            shotCount = 1;
        }

        ObjectNode root = objectMapper.createObjectNode();
        root.put("version", "2.1-fallback");
        root.put("scriptSummary", "兜底规划（LLM 不可用）");
        root.put("scriptIntent", "按口播句意生成空镜");
        root.put("estimatedTotalSec", countPlan.estimatedVideoSec());
        root.put("targetBrollTotalSec", countPlan.targetBrollTotalSec());
        root.put("targetBrollShotCount", shotCount);

        ArrayNode brollShots = objectMapper.createArrayNode();
        List<String> anchors = extractSpacedScriptAnchors(scriptText, shotCount);
        for (int i = 0; i < anchors.size(); i++) {
            String anchor = anchors.get(i);
            ObjectNode shot = objectMapper.createObjectNode();
            shot.put("shotId", "broll-" + (i + 1));
            shot.put("scriptAnchor", anchor);
            SalesBrollVisualIntentAssembler.ensureIntentBrief(shot, anchor);
            SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shot,
                    (ObjectNode) shot.get(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF), anchor);
            String visualIntent = SalesBrollSelectionValidator.repairVisualIntentIfNeeded(anchor,
                    shot.path("visualIntent").asText(""), shot);
            shot.put("visualIntent", visualIntent);
            String videoPrompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visualIntent);

            shot.put("selectionReason", "可视化口播原句意象");
            shot.put("videoPrompt", videoPrompt);
            shot.put("durationSec", SalesBrollTimelineAligner.brollDurationSecondsForAnchor(anchor));
            SalesBrollVideoPromptRefiner.fillDefaultPlanningHints(shot, anchor, visualIntent);
            brollShots.add(shot);
        }
        root.set("brollShots", brollShots);
        return root;
    }

    /** 兜底选句：跳过片头钩子区，相邻空镜估算时间轴至少间隔 MIN_BROLL_GAP_SEC，分句序号至少隔 MIN_PLANNING_CLAUSE_INDEX_GAP */
    private static List<String> extractSpacedScriptAnchors(String scriptText, int maxCount) {
        String normalized = scriptText.replace("\r\n", "\n").trim();
        String[] parts = normalized.split(SalesBrollSelectionValidator.SCRIPT_CLAUSE_DELIMITER_REGEX);
        List<String> sentences = Arrays.stream(parts)
                .map(String::trim)
                .filter(s -> s.length() >= 6)
                .toList();
        if (sentences.isEmpty()) {
            return List.of(normalized.length() > 40 ? normalized.substring(0, 40) : normalized);
        }
        double videoSec = SalesBrollTimelineAligner.estimateDurationSec(scriptText);
        double minGap = SalesBrollTimelineAligner.MIN_BROLL_GAP_SEC;
        int minClauseGap = SalesBrollSelectionValidator.MIN_PLANNING_CLAUSE_INDEX_GAP;
        List<String> picked = new ArrayList<>();
        double lastEndSec = -minGap;
        int lastClauseIdx = Integer.MIN_VALUE;
        for (String sentence : sentences) {
            if (picked.size() >= maxCount) {
                break;
            }
            if (SalesBrollTimelineAligner.isHookZoneAnchor(scriptText, sentence, videoSec)) {
                continue;
            }
            int charStart = SalesBrollSelectionValidator.findAnchorCharStart(scriptText, sentence);
            int clauseIdx = SalesBrollSelectionValidator.clauseIndexAtChar(scriptText, charStart);
            if (clauseIdx <= 0) {
                continue;
            }
            if (lastClauseIdx != Integer.MIN_VALUE && clauseIdx - lastClauseIdx < minClauseGap) {
                continue;
            }
            double startSec = SalesBrollTimelineAligner.estimatePlanningInsertStartSec(
                    scriptText, sentence, videoSec);
            double durationSec = SalesBrollTimelineAligner.brollDurationForAnchor(sentence);
            if (startSec < lastEndSec + minGap) {
                continue;
            }
            picked.add(sentence);
            lastEndSec = startSec + durationSec;
            lastClauseIdx = clauseIdx;
        }
        if (picked.isEmpty()) {
            for (String sentence : sentences) {
                if (!SalesBrollTimelineAligner.isHookZoneAnchor(scriptText, sentence, videoSec)) {
                    int charStart = SalesBrollSelectionValidator.findAnchorCharStart(scriptText, sentence);
                    if (SalesBrollSelectionValidator.clauseIndexAtChar(scriptText, charStart) > 0) {
                        picked.add(sentence);
                        break;
                    }
                }
            }
        }
        return picked;
    }

    private int recommendBrollCountForScript(String scriptText) {
        if (StrUtil.isBlank(scriptText)) {
            return 0;
        }
        SalesBrollTimelineAligner.BrollShotCountPlan plan =
                SalesBrollTimelineAligner.planBrollShotCount(scriptText);
        int recommended = plan.recommendedShotCount();
        int cap = absoluteMaxBrollShots();
        if (cap > 0) {
            recommended = Math.min(recommended, cap);
        }
        return Math.max(0, recommended);
    }

    private static String extractScriptAnchorFallback(String scriptText, int shotIndex) {
        String normalized = scriptText.replace("\r\n", "\n").trim();
        String[] parts = normalized.split("[。！？\\n]+");
        List<String> sentences = Arrays.stream(parts)
                .map(String::trim)
                .filter(s -> s.length() >= 6)
                .toList();
        if (sentences.isEmpty()) {
            return normalized.length() > 40 ? normalized.substring(0, 40) : normalized;
        }
        int idx = Math.min(shotIndex, sentences.size() - 1);
        return sentences.get(idx);
    }

    private String chatCompletion(String systemPrompt, String userPrompt, double temperature, int maxTokens) {
        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", Arrays.asList(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        ));
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        ResponseEntity<Map> response = restTemplate.exchange(endpoint, HttpMethod.POST, entity, Map.class);
        if (response.getStatusCode() != HttpStatus.OK || response.getBody() == null) {
            throw new IllegalStateException("LLM 响应异常: " + response.getStatusCode());
        }
        Map<String, Object> body = response.getBody();
        List<Map<String, Object>> choices = (List<Map<String, Object>>) body.get("choices");
        if (choices == null || choices.isEmpty()) {
            throw new IllegalStateException("LLM 未返回 choices");
        }
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        return (String) message.get("content");
    }

    private JsonNode parsePlanJson(String content) throws Exception {
        if (StrUtil.isBlank(content)) {
            throw new IllegalArgumentException("LLM 返回为空");
        }
        String jsonStr = content.trim();
        int fenceStart = jsonStr.indexOf("```json");
        if (fenceStart >= 0) {
            jsonStr = jsonStr.substring(fenceStart + 7);
            int fenceEnd = jsonStr.indexOf("```");
            if (fenceEnd > 0) {
                jsonStr = jsonStr.substring(0, fenceEnd);
            }
        }
        int start = jsonStr.indexOf('{');
        int end = jsonStr.lastIndexOf('}');
        if (start >= 0 && end > start) {
            jsonStr = jsonStr.substring(start, end + 1);
        }
        return objectMapper.readTree(jsonStr);
    }
}
