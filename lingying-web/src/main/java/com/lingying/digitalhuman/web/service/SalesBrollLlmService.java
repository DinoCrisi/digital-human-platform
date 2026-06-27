package com.lingying.digitalhuman.web.service;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.web.config.SalesBrollSeedance2Properties;
import com.lingying.digitalhuman.web.service.broll.SalesBrollPlanFields;
import com.lingying.digitalhuman.web.service.broll.SalesBrollTimelineAligner;
import com.lingying.digitalhuman.web.service.broll.SalesBrollVideoPromptRefiner;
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

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 根据口播文案规划时间轴分段，并标注哪些片段适合「空镜」及对应 Seedance 文生视频提示词。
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

    private int absoluteMaxBrollShots() {
        return seedance2Properties.getMaxBrollShotsPerBatch();
    }

    /** LLM 不可用时的兜底空镜条数：按口播长度与句数估算 */
    private int recommendBrollCountForScript(String scriptText) {
        if (StrUtil.isBlank(scriptText)) {
            return 0;
        }
        String normalized = scriptText.replace("\r\n", "\n").trim();
        long sentences = java.util.Arrays.stream(normalized.split("[。！？\\n]+"))
                .map(String::trim)
                .filter(s -> s.length() >= 6)
                .count();
        double durationSec = SalesBrollTimelineAligner.estimateDurationSec(scriptText);
        int byDuration = (int) Math.ceil(durationSec / 10.0);
        int bySentences = sentences >= 1 ? Math.max(1, (int) Math.ceil(sentences * 0.65)) : 0;
        int recommended = Math.max(byDuration, bySentences);
        if (normalized.length() < 40) {
            recommended = sentences >= 1 ? Math.min(2, Math.max(1, recommended)) : 0;
        }
        int cap = absoluteMaxBrollShots();
        if (cap > 0) {
            recommended = Math.min(recommended, cap);
        }
        return Math.max(0, recommended);
    }

    public JsonNode planBrollFromScript(String scriptText) {
        String systemPrompt = buildPlanSystemPrompt();
        String userPrompt = buildPlanUserPrompt(scriptText);
        try {
            String content = chatCompletion(systemPrompt, userPrompt, 0.32, 8000);
            JsonNode plan = parsePlanJson(content);
            enrichInsertFrames(plan);
            syncAndValidatePlan(plan, scriptText.trim());
            refineBrollVideoPromptsWithLlm(plan, scriptText.trim());
            log.info("========== [销售创作台·空镜] LLM 规划完成 ==========");
            log.info("{}", objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(plan));
            return plan;
        } catch (Exception e) {
            log.error("[销售创作台·空镜] LLM 规划失败，使用兜底规划", e);
            JsonNode fallback = buildFallbackPlan(scriptText);
            enrichInsertFrames(fallback);
            syncAndValidatePlan(fallback, scriptText.trim());
            try {
                log.info("{}", objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(fallback));
            } catch (Exception ignored) {
                log.info("fallback plan: {}", fallback);
            }
            return fallback;
        }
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

    private String buildPlanSystemPrompt() {
        int absoluteMax = absoluteMaxBrollShots();
        String capHint = absoluteMax > 0
                ? "系统硬性上限为 " + absoluteMax + " 条，不得超过。"
                : "条数无固定上限，完全由口播内容决定。";
        return """
                你是资深短视频剪辑导演兼分镜策划，专门根据「口播文案」规划数字人出镜(talking_head)与空镜(B-roll)时间轴。
                核心原则：空镜必须「看得懂、对得上」——观众听到 scriptAnchor 那句口播时，空镜画面应直接可视化该句的具体意象，禁止无关泛化素材。
                
                ## 策划流程（在脑中完成，输出 JSON 即可）
                1. 通读口播，按句号/分句拆成语义段 segment（建议 4~10 段），按中文约 4 字/秒估算 startSec/endSec。
                2. 逐句提取「可被拍成画面」的具体元素：人物关系、动作、物体、场景、时间、情绪；必须从 scriptAnchor 原文摘取关键词并体现在 visualIntent / videoPrompt 中。
                3. 自行判断需要多少条空镜：仅对「口播信息密度高、数字人直述偏干、用画面更有感染力」的句子规划 broll；开头钩子（前 2~3 秒）、结尾 CTA（最后 2~3 秒）、强人设自述保留 talking_head。
                4. 每条 broll 写作顺序固定：scriptAnchor（口播逐字摘录）→ visualIntent（中文分镜：主体/动作/道具/场景，须逐词对应 anchor）→ videoPrompt（英文，把 visualIntent 逐条翻译成可拍摄画面，禁止跳步或泛化）。
                
                ## 空镜数量（根据口播内容自行决定，适当多规划几条以增强画面感）
                - 通读全文后决定 brollShots 条数，%s
                - 参考尺度（非硬性，倾向多插）：口播约 30 字以内 1~2 条；30~120 字 2~5 条；120~300 字 4~8 条；300 字以上 6~12 条。
                - 凡含具体名词、动作、场景、数据、对比的句子，优先规划空镜；抽象过渡句可保留 talking_head。
                - 相邻两条空镜在口播时间轴上建议间隔 ≥ 4 秒；只要画面与 anchor 契合，可适度增加空镜密度。
                - 在质量达标前提下，宁可多 1~2 条贴切空镜，也不要整段口播只有数字人直述。
                
                ## 插入时机（scriptAnchor 决定插入点，务必精准）
                - scriptAnchor 必须是口播原文中的完整句子或分句（逐字摘录）；系统会在 anchor 片段的中后段对齐口播，请优先选「画面意象最具体」的那一句或半句，不要选过长的整段。
                - 优先选观众「正在听到该意象关键词」的分句做 anchor（如含具体名词/动作/场景的那句），不要选上下句无关内容。
                - 同一段口播若有多句具象描写，可分别规划空镜；关键论据句、具象描写句、数据/案例句优先于抽象总结句。
                
                ## 空镜内容合理性（必须遵守）
                - 画面逻辑自洽：符合现实物理与常识，避免超现实、魔法、文字标题、图表 UI、新闻字幕。
                - 语义强绑定：videoPrompt 中的主体/动作/道具必须能在 scriptAnchor 中找到明确依据；visualIntent 须写出「听到 anchor 中 XX 词时看到 XX 画面」。
                - 人物处理：尽量无正脸；若文案涉及人，用背影、手部特写、局部轮廓、剪影，且与 scriptAnchor 描述一致。
                - 背景与场景：完全由 scriptAnchor 口播语义决定，勿引入与口播无关的泛化背景设定。
                - 时长：每条 broll durationSec 固定 4；insertEndFrame - insertStartFrame + 1 ≈ durationSec * timelineFps；系统会按 anchor 在全文中的位置自动重算 startSec/endSec/帧区间。
                
                ## 本土化与禁英文画面（极其重要，除非 scriptAnchor 明确涉及海外/英文/外国人）
                - 默认场景：中国大陆日常生活/办公/家庭/城市/乡村，中式道具与环境（人民币、中式家居、国内常见场景）。
                - 默认人物：东方面孔或仅背影/手部/剪影；禁止出现白人/黑人/欧美面孔、西式街景、英文招牌，除非 scriptAnchor 原文提到外国、海外、英文、美元、纽约等。
                - 画面中禁止任何英文字母、英文菜单/路牌/包装/字幕/Logo；禁止外语标识。
                - videoPrompt 用英文撰写（供 Seedance），但描述的内容必须是中文语境下的具体画面，不得写 "Western city", "Caucasian", "English sign" 等，除非 anchor 要求。
                
                ## videoPrompt 写法（英文，供 Seedance 2.0 文生视频，每条 55~110 英文词）
                必须按 visualIntent 的 4 要素写满，缺一不可：
                (1) Subject：谁/什么（手、背影、物体、建筑局部，禁止正脸）
                (2) Action：正在发生什么（holding / placing / opening / transferring 等动词，须对应 anchor 动作）
                (3) Props & setting：可见道具与中式场景（须来自 anchor 名词，如当铺票据、红漆匣、手机转账界面勿出现英文 UI）
                (4) Camera & light：镜头与光线（如 close-up / over-shoulder / slow push-in / warm window light）
                开头固定以 "Cinematic vertical 9:16 documentary b-roll," 起句；结尾附硬约束：no human face, no text, no English signs。
                
                优秀示例（anchor=刚接手家业就把陪嫁和名下3个当铺的收益单独划了出来）：
                Cinematic vertical 9:16 documentary b-roll, close-up of a woman's hand in Qing dynasty silver bracelet sliding pawn tickets and jewelry deeds into a separate red sandalwood box, pushing it away from a stack of clan family ledger books on a wooden desk, warm candlelight, shallow depth of field, slow push-in, mainland China antique interior, no human face, no text, no English signs
                
                劣质示例（禁止）：
                - "Beautiful emotional scene about family and wealth"（无具体主体动作）
                - "Cinematic b-roll illustrating the story"（未落实 anchor 名词）
                - 仅写氛围词 atmospheric / stunning / heartwarming 而无道具动作
                
                ## 时间轴与帧（由系统自动计算，你只需保证 scriptAnchor 准确）
                - timelineFps 固定 30；startSec/endSec/insertStartFrame/insertEndFrame 可填估算值，系统会按 scriptAnchor 在口播全文中的字序自动对齐。
                - brollShots 条数由你根据口播内容决定；每条 durationSec 固定 4 秒。
                
                ## 输出格式（仅输出一个 JSON 对象，不要 markdown 其它说明）
                {
                  "version": "1.2",
                  "timelineFps": 30,
                  "scriptSummary": "一句话概括口播主题",
                  "estimatedTotalSec": 60,
                  "segments": [
                    {
                      "segmentIndex": 1,
                      "type": "talking_head",
                      "startSec": 0,
                      "endSec": 6,
                      "insertStartFrame": null,
                      "insertEndFrame": null,
                      "scriptExcerpt": "该段口播原文摘录",
                      "reason": null,
                      "videoPrompt": null
                    },
                    {
                      "segmentIndex": 2,
                      "type": "broll",
                      "startSec": 6,
                      "endSec": 9,
                      "insertStartFrame": 180,
                      "insertEndFrame": 269,
                      "scriptExcerpt": "与 scriptAnchor 相同的口播原文摘录",
                      "reason": "中文：为何此句适合空镜、与文案如何契合",
                      "videoPrompt": "English cinematic b-roll prompt tied to scriptExcerpt..."
                    }
                  ],
                  "brollShots": [
                    {
                      "shotId": "broll-1",
                      "segmentIndex": 2,
                      "startSec": 6,
                      "endSec": 9,
                      "insertStartFrame": 180,
                      "insertEndFrame": 269,
                      "durationSec": 4,
                      "scriptAnchor": "口播原文逐字摘录，必须与对应 segment.scriptExcerpt 一致",
                      "visualIntent": "中文：空镜画面如何可视化该句口播",
                      "videoPrompt": "与 segment.videoPrompt 完全一致"
                    }
                  ]
                }
                
                规则：
                - brollShots 仅包含需生成的空镜，条数由口播内容决定；每条必填 scriptAnchor、visualIntent、insertStartFrame、insertEndFrame、videoPrompt。
                - talking_head 的 videoPrompt 与 insertStartFrame/insertEndFrame 必须为 null。
                - 禁止输出与口播主题/词句无关的空镜方案。
                """.formatted(capHint);
    }

    private String buildPlanUserPrompt(String scriptText) {
        int absoluteMax = absoluteMaxBrollShots();
        String capLine = absoluteMax > 0
                ? "空镜总数不得超过 " + absoluteMax + " 条。"
                : "空镜总数由口播内容与表达需要自行决定，无固定条数。";
        return """
                请为以下口播文案规划空镜 JSON（version 1.2）。
                
                【口播文案（空镜必须逐句对齐，scriptAnchor 只能从此处原文摘录）】
                %s
                
                【额外要求】
                1. 先理解口播主题、长度与情绪，尽可能为适合画面表现的原句规划空镜（略偏多优于偏少，但仍须与 anchor 精准对应）。%s
                2. 每条 broll：scriptAnchor 逐字摘录；visualIntent 用「主体+动作+道具+场景」四要素写清；videoPrompt 必须是 visualIntent 的英文分镜稿（含具体动词与名词），禁止比 visualIntent 更空泛。
                3. 写 videoPrompt 前先在脑中对照：观众听到 anchor 的哪个词时，画面里必须出现哪个物体/动作？对不上的要重写。
                4. 插入位置：scriptAnchor 对准「正在讲述画面意象」的分句（宜短、宜具体），系统会在该分句口播进行中后段插入空镜；避开片头钩子与片尾 CTA；相邻空镜间隔 ≥ 4 秒。
                5. 本土化：默认中国大陆场景与中式道具；不要出现英文文字、英文招牌、外国人/西方面孔，除非 anchor 原文明确涉及海外、英文或外国人。
                6. 避免与口播无关的泛化素材；每条 videoPrompt 至少包含 1 个可见动作动词 + 2 个来自 anchor 的具体名词（人名除外）。
                7. 输出完整 JSON，含 timelineFps=30 与帧区间。
                """.formatted(scriptText.trim(), capLine);
    }

    /**
     * 补全或校正空镜插入首帧/尾帧（LLM 漏填时按 startSec/endSec 与 timelineFps 推算）。
     */
    private void enrichInsertFrames(JsonNode plan) {
        if (!(plan instanceof ObjectNode root)) {
            return;
        }
        int fps = root.path("timelineFps").asInt(30);
        if (fps <= 0) {
            fps = 30;
        }
        root.put("timelineFps", fps);

        JsonNode segments = root.get("segments");
        if (segments instanceof ArrayNode segmentArray) {
            for (JsonNode seg : segmentArray) {
                if (seg instanceof ObjectNode segObj && "broll".equals(segObj.path("type").asText())) {
                    fillInsertFrames(segObj, fps);
                }
            }
        }

        JsonNode shots = root.get("brollShots");
        if (shots instanceof ArrayNode shotArray) {
            for (JsonNode shot : shotArray) {
                if (shot instanceof ObjectNode shotObj) {
                    fillInsertFrames(shotObj, fps);
                }
            }
        }
    }

    private void fillInsertFrames(ObjectNode node, int fps) {
        double startSec = node.path("startSec").asDouble(Double.NaN);
        double endSec = node.path("endSec").asDouble(Double.NaN);
        int durationSec = node.path("durationSec").asInt(0);

        if (Double.isNaN(startSec) && node.has("insertStartFrame") && !node.get("insertStartFrame").isNull()) {
            startSec = node.get("insertStartFrame").asInt() / (double) fps;
            node.put("startSec", startSec);
        }
        if (Double.isNaN(endSec)) {
            if (!Double.isNaN(startSec) && durationSec > 0) {
                endSec = startSec + durationSec;
                node.put("endSec", endSec);
            } else if (node.has("insertEndFrame") && !node.get("insertEndFrame").isNull()) {
                endSec = (node.get("insertEndFrame").asInt() + 1) / (double) fps;
                node.put("endSec", endSec);
            }
        }

        if (!node.has("insertStartFrame") || node.get("insertStartFrame").isNull()) {
            if (!Double.isNaN(startSec)) {
                node.put("insertStartFrame", secToStartFrame(startSec, fps));
            }
        }
        if (!node.has("insertEndFrame") || node.get("insertEndFrame").isNull()) {
            if (!Double.isNaN(endSec)) {
                node.put("insertEndFrame", secToEndFrame(endSec, fps));
            } else if (!Double.isNaN(startSec) && durationSec > 0) {
                node.put("insertEndFrame", secToEndFrame(startSec + durationSec, fps));
            }
        }

        int startFrame = node.path("insertStartFrame").asInt(-1);
        int endFrame = node.path("insertEndFrame").asInt(-1);
        if (startFrame >= 0 && endFrame >= 0 && endFrame <= startFrame && !Double.isNaN(endSec) && !Double.isNaN(startSec)) {
            node.put("insertEndFrame", secToEndFrame(endSec, fps));
        }
    }

    private static int secToStartFrame(double startSec, int fps) {
        return Math.max(0, (int) Math.round(startSec * fps));
    }

    private static int secToEndFrame(double endSec, int fps) {
        return Math.max(0, (int) Math.round(endSec * fps) - 1);
    }

    /**
     * 规划后校正：限制条数、同步 segment 字段、按口播对齐时间轴与时长、校验 scriptAnchor 与口播原文关系。
     */
    private void syncAndValidatePlan(JsonNode plan, String scriptText) {
        if (!(plan instanceof ObjectNode root) || StrUtil.isBlank(scriptText)) {
            return;
        }
        Map<Integer, ObjectNode> brollSegments = new HashMap<>();
        JsonNode segments = root.get("segments");
        if (segments instanceof ArrayNode segmentArray) {
            for (JsonNode seg : segmentArray) {
                if (seg instanceof ObjectNode segObj
                        && "broll".equals(segObj.path("type").asText())
                        && segObj.has("segmentIndex")) {
                    brollSegments.put(segObj.get("segmentIndex").asInt(), segObj);
                }
            }
        }

        JsonNode shots = root.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray) || shotArray.isEmpty()) {
            return;
        }

        int fps = root.path("timelineFps").asInt(30);
        if (fps <= 0) {
            fps = 30;
        }

        ArrayNode trimmed = objectMapper.createArrayNode();
        int count = 0;
        int absoluteMax = absoluteMaxBrollShots();
        for (JsonNode shot : shotArray) {
            if (!(shot instanceof ObjectNode shotObj)) {
                continue;
            }
            if (absoluteMax > 0 && count >= absoluteMax) {
                log.warn("[销售创作台·空镜] 规划空镜 {} 条超过绝对上限 {}，已截断", shotArray.size(), absoluteMax);
                break;
            }
            int segmentIndex = shotObj.path("segmentIndex").asInt(-1);
            ObjectNode seg = brollSegments.get(segmentIndex);

            if (StrUtil.isBlank(shotObj.path("scriptAnchor").asText()) && seg != null) {
                String excerpt = seg.path("scriptExcerpt").asText("");
                if (StrUtil.isNotBlank(excerpt)) {
                    shotObj.put("scriptAnchor", excerpt);
                }
            }
            if (StrUtil.isBlank(shotObj.path("scriptAnchor").asText())) {
                shotObj.put("scriptAnchor", extractScriptAnchorFallback(scriptText, count));
            }

            if (StrUtil.isBlank(shotObj.path("visualIntent").asText()) && seg != null) {
                String reason = seg.path("reason").asText("");
                if (StrUtil.isNotBlank(reason)) {
                    shotObj.put("visualIntent", reason);
                }
            }

            String existingPrompt = SalesBrollPlanFields.readVideoPrompt(shotObj);
            if (StrUtil.isBlank(existingPrompt) && seg != null) {
                existingPrompt = SalesBrollPlanFields.readVideoPrompt(seg);
            }
            String anchor = shotObj.path("scriptAnchor").asText("");
            String visualIntent = shotObj.path("visualIntent").asText("");
            String polished = SalesBrollVideoPromptRefiner.polish(existingPrompt, anchor, visualIntent);
            if (SalesBrollVideoPromptRefiner.isWeakPrompt(polished, anchor, visualIntent)) {
                polished = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visualIntent);
                log.info("[销售创作台·空镜] shotId={} 原 videoPrompt 偏弱，已用 anchor/visualIntent 模板补强",
                        shotObj.path("shotId").asText("?"));
            }
            SalesBrollPlanFields.writeVideoPrompt(shotObj, polished);

            shotObj.put("durationSec", (int) SalesBrollTimelineAligner.BROLL_DURATION_SEC);
            fillInsertFrames(shotObj, fps);

            anchor = shotObj.path("scriptAnchor").asText("");
            if (!scriptText.contains(anchor.trim()) && anchor.length() > 4) {
                log.warn("[销售创作台·空镜] scriptAnchor 未在口播原文中精确匹配，shotId={} anchor={}",
                        shotObj.path("shotId").asText("?"), anchor);
            }

            trimmed.add(shotObj);
            count++;
        }
        root.set("brollShots", trimmed);
        root.put("version", "1.2");

        double estimatedSec = root.path("estimatedTotalSec").asDouble(0);
        if (estimatedSec <= 0) {
            estimatedSec = SalesBrollTimelineAligner.estimateDurationSec(scriptText);
            root.put("estimatedTotalSec", estimatedSec);
        }
        SalesBrollTimelineAligner.applyToPlan(root, scriptText, fps);
    }

    private static String extractScriptAnchorFallback(String scriptText, int shotIndex) {
        String normalized = scriptText.replace("\r\n", "\n").trim();
        String[] parts = normalized.split("[。！？\\n]+");
        List<String> sentences = java.util.Arrays.stream(parts)
                .map(String::trim)
                .filter(s -> s.length() >= 6)
                .toList();
        if (sentences.isEmpty()) {
            return normalized.length() > 40 ? normalized.substring(0, 40) : normalized;
        }
        int idx = Math.min(shotIndex, sentences.size() - 1);
        return sentences.get(idx);
    }

    /**
     * 二次 LLM 精修：将 visualIntent + scriptAnchor 落实为更具体、可拍摄的 Seedance 英文 videoPrompt。
     */
    private void refineBrollVideoPromptsWithLlm(JsonNode plan, String scriptText) {
        if (!(plan instanceof ObjectNode root) || StrUtil.isBlank(apiKey)) {
            return;
        }
        JsonNode shots = root.get("brollShots");
        if (!(shots instanceof ArrayNode shotArray) || shotArray.isEmpty()) {
            return;
        }
        try {
            ArrayNode batch = objectMapper.createArrayNode();
            for (JsonNode shot : shotArray) {
                if (!(shot instanceof ObjectNode shotObj)) {
                    continue;
                }
                ObjectNode item = objectMapper.createObjectNode();
                item.put("shotId", shotObj.path("shotId").asText("broll"));
                item.put("scriptAnchor", shotObj.path("scriptAnchor").asText(""));
                item.put("visualIntent", shotObj.path("visualIntent").asText(""));
                item.put("currentVideoPrompt", SalesBrollPlanFields.readVideoPrompt(shotObj));
                batch.add(item);
            }
            if (batch.isEmpty()) {
                return;
            }
            String userPayload = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(batch);
            String system = """
                    你是 Seedance 2.0 空镜分镜师。根据每条的中文 scriptAnchor 与 visualIntent，改写为英文 videoPrompt。
                    要求：
                    - 每条 55~110 英文词；以 "Cinematic vertical 9:16 documentary b-roll," 开头
                    - 必须包含：具体主体 + 正在发生的动作动词 + 来自 anchor 的可见道具/场景 + 镜头运动 + 光线
                    - 严格对应口播，禁止 beautiful scene / emotional moment / illustrating the story 等空泛句
                    - 默认中国大陆中式场景；无正脸；无画面文字；无英文招牌（除非 anchor 明确海外）
                    - 仅输出 JSON：{"prompts":[{"shotId":"...","videoPrompt":"..."}]}
                    """;
            String user = "口播全文（仅供理解语境）：\n" + scriptText + "\n\n请精修以下空镜提示词：\n" + userPayload;
            String content = chatCompletion(system, user, 0.22, 6000);
            JsonNode refined = parsePlanJson(content);
            JsonNode prompts = refined.path("prompts");
            if (!prompts.isArray()) {
                log.warn("[销售创作台·空镜] videoPrompt 精修返回格式异常，保留原提示词");
                return;
            }
            Map<String, String> byShotId = new HashMap<>();
            for (JsonNode p : prompts) {
                String shotId = p.path("shotId").asText("");
                String vp = p.path("videoPrompt").asText("");
                if (StrUtil.isNotBlank(shotId) && StrUtil.isNotBlank(vp)) {
                    byShotId.put(shotId, vp.trim());
                }
            }
            int updated = 0;
            for (JsonNode shot : shotArray) {
                if (!(shot instanceof ObjectNode shotObj)) {
                    continue;
                }
                String shotId = shotObj.path("shotId").asText("");
                String refinedPrompt = byShotId.get(shotId);
                if (StrUtil.isBlank(refinedPrompt)) {
                    continue;
                }
                String anchor = shotObj.path("scriptAnchor").asText("");
                String visualIntent = shotObj.path("visualIntent").asText("");
                refinedPrompt = SalesBrollVideoPromptRefiner.polish(refinedPrompt, anchor, visualIntent);
                SalesBrollPlanFields.writeVideoPrompt(shotObj, refinedPrompt);
                updated++;
            }
            log.info("[销售创作台·空镜] videoPrompt LLM 精修完成，更新 {} / {} 条", updated, shotArray.size());
        } catch (Exception e) {
            log.warn("[销售创作台·空镜] videoPrompt LLM 精修失败，保留校验后提示词: {}", e.getMessage());
        }
    }

    private JsonNode buildFallbackPlan(String scriptText) {
        try {
            int shotCount = recommendBrollCountForScript(scriptText);
            if (shotCount <= 0) {
                shotCount = 1;
            }
            String excerpt = scriptText.length() > 80 ? scriptText.substring(0, 80) + "..." : scriptText;

            ObjectNode root = objectMapper.createObjectNode();
            root.put("version", "1.2-fallback");
            root.put("timelineFps", 30);
            root.put("scriptSummary", "兜底规划（LLM 不可用，按口播句意生成空镜）");
            root.put("estimatedTotalSec", SalesBrollTimelineAligner.estimateDurationSec(scriptText));

            ArrayNode segments = objectMapper.createArrayNode();
            ArrayNode brollShots = objectMapper.createArrayNode();

            ObjectNode head = objectMapper.createObjectNode();
            head.put("segmentIndex", 1);
            head.put("type", "talking_head");
            head.put("startSec", 0);
            head.put("endSec", 2);
            head.putNull("insertStartFrame");
            head.putNull("insertEndFrame");
            head.put("scriptExcerpt", excerpt);
            head.putNull("reason");
            head.putNull("videoPrompt");
            segments.add(head);

            int segmentIndex = 2;
            for (int i = 0; i < shotCount; i++) {
                String anchor = extractScriptAnchorFallback(scriptText, i);
                String visualIntent = "将口播「" + anchor + "」中的具体人物、动作、道具拍成可理解的纪实空镜";
                String videoPrompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visualIntent);

                ObjectNode brollSeg = objectMapper.createObjectNode();
                brollSeg.put("segmentIndex", segmentIndex);
                brollSeg.put("type", "broll");
                brollSeg.put("startSec", 0);
                brollSeg.put("endSec", 3);
                brollSeg.putNull("insertStartFrame");
                brollSeg.putNull("insertEndFrame");
                brollSeg.put("scriptExcerpt", anchor);
                brollSeg.put("reason", "可视化口播原句意象");
                brollSeg.put("videoPrompt", videoPrompt);
                segments.add(brollSeg);

                ObjectNode shot = objectMapper.createObjectNode();
                shot.put("shotId", "broll-" + (i + 1));
                shot.put("segmentIndex", segmentIndex);
                shot.put("startSec", 0);
                shot.put("endSec", 3);
                shot.put("durationSec", (int) SalesBrollTimelineAligner.BROLL_DURATION_SEC);
                shot.put("scriptAnchor", anchor);
                shot.put("visualIntent", visualIntent);
                shot.put("videoPrompt", videoPrompt);
                brollShots.add(shot);

                segmentIndex++;

                if (i < shotCount - 1) {
                    ObjectNode gap = objectMapper.createObjectNode();
                    gap.put("segmentIndex", segmentIndex);
                    gap.put("type", "talking_head");
                    gap.put("startSec", 0);
                    gap.put("endSec", 1);
                    gap.putNull("insertStartFrame");
                    gap.putNull("insertEndFrame");
                    gap.put("scriptExcerpt", "过渡");
                    gap.putNull("reason");
                    gap.putNull("videoPrompt");
                    segments.add(gap);
                    segmentIndex++;
                }
            }

            root.set("segments", segments);
            root.set("brollShots", brollShots);
            return root;
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }
}
