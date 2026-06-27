package com.lingying.digitalhuman.web.service;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.volcengine.ark.runtime.model.completion.chat.ChatCompletionChoice;
import com.volcengine.ark.runtime.model.completion.chat.ChatCompletionChunk;
import com.volcengine.ark.runtime.model.completion.chat.ChatCompletionRequest;
import com.volcengine.ark.runtime.model.completion.chat.ChatMessage;
import com.volcengine.ark.runtime.model.completion.chat.ChatMessageRole;
import com.volcengine.ark.runtime.service.ArkService;
import io.reactivex.Flowable;
import org.redisson.api.RBucket;
import org.redisson.api.RScoredSortedSet;
import org.redisson.api.RedissonClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import com.lingying.digitalhuman.web.utils.SecurityUtils;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class LlmScriptService {

    @Value("${llm.doubao.api-key:5f46e3d5-76b2-4272-8875-cfd94c8df002}")
    private String apiKey;

    @Value("${llm.doubao.model:doubao-seed-2-0-pro-260215}")
    private String model;

    @Value("${llm.doubao.endpoint:https://ark.cn-beijing.volces.com/api/v3/chat/completions}")
    private String endpoint;

    private final ObjectMapper objectMapper;
    private final RedissonClient redissonClient;
    private final ArkService llmArkService;
    private JsonNode knowledgeBase;

    /** v5：按日 + 用户 + 参数组合缓存推荐结果 */
    private static final String CACHE_KEY_PREFIX = "lingying:script:recommend:v5:";
    /** 每日首次推荐随机默认参数（按用户） */
    private static final String DAILY_PARAMS_KEY_PREFIX = "lingying:script:recommend:daily-params:v5:";
    /** 用户当日最新一次推荐（含重新生成），刷新页面优先读取 */
    private static final String LAST_RECOMMEND_KEY_PREFIX = "lingying:script:recommend:last:v5:";
    /** 近 N 天已用历史人物/事件（版本一鉴史架构去重） */
    private static final String USED_HISTORY_KEY = "lingying:script:recommend:used-history:v1";
    private static final int CACHE_EXPIRE_HOURS = 24;
    private static final int USED_HISTORY_DAYS = 7;

    private static final String KB_CLOSING_GENERATE =
            "（以上为风格与结构参考，勿照搬原文；须严格结合用户要求独立创作新文案）\n\n";
    private static final String KB_CLOSING_MODIFY =
            "（以上为知识库中的销售案例参考，可根据类似风格调整脚本）\n";
    private static final String RECOMMEND_FAILED_MSG = "文案推荐生成失败，请稍后点击「重新生成」重试";

    public LlmScriptService(
            RedissonClient redissonClient,
            @Autowired(required = false) @Qualifier("llmArkService") ArkService llmArkService) {
        this.objectMapper = new ObjectMapper();
        this.redissonClient = redissonClient;
        this.llmArkService = llmArkService;
        loadKnowledgeBase();
    }

    private void loadKnowledgeBase() {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("knowledge-base/销售知识库.json")) {
            if (is != null) {
                knowledgeBase = objectMapper.readTree(is);
            }
        } catch (IOException e) {
            knowledgeBase = null;
        }
    }

    /** 注入知识库全部有效案例，analysis_result 不截断。 */
    private void appendAllKnowledgeSamples(StringBuilder prompt, String closingHint) {
        if (knowledgeBase == null || !knowledgeBase.isArray()) {
            return;
        }
        List<JsonNode> candidates = new ArrayList<>();
        for (JsonNode item : knowledgeBase) {
            if (item == null || !item.has("filename") || !item.has("analysis_result")) {
                continue;
            }
            String filename = item.get("filename").asText("");
            String analysis = item.get("analysis_result").asText("");
            if (StrUtil.isNotBlank(filename) && StrUtil.isNotBlank(analysis)) {
                candidates.add(item);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        prompt.append("## 知识库参考（全部 ").append(candidates.size()).append(" 条销售视频分析案例）\n\n");
        for (int i = 0; i < candidates.size(); i++) {
            JsonNode item = candidates.get(i);
            String filename = item.get("filename").asText().replace(".mp4", "");
            String analysis = item.get("analysis_result").asText();
            prompt.append("### 参考案例 ").append(i + 1).append("：").append(filename).append("\n");
            prompt.append(analysis).append("\n\n");
        }
        if (StrUtil.isNotBlank(closingHint)) {
            prompt.append(closingHint);
        }
    }

    private void appendGenerateExpertBase(StringBuilder system) {
        system.append("你是金融保险口播文案撰写专家。根据用户描述的要求生成一条适合短视频口播的中文文案。\n");
        system.append("严格依据用户描述创作，不要擅自添加用户未提及的人设、受众或产品设定。\n");
        appendComplianceAndSensitiveWordRules(system);
        appendAllKnowledgeSamples(system, KB_CLOSING_GENERATE);
    }

    public String modifyScript(String originalContent, String modificationRequest) {
        String systemPrompt = buildSystemPrompt();
        String userPrompt = buildUserPrompt(originalContent, modificationRequest);

        try {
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
            requestBody.put("temperature", 0.7);
            requestBody.put("max_tokens", 2000);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
            ResponseEntity<Map> response = restTemplate.exchange(endpoint, HttpMethod.POST, entity, Map.class);

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                List<Map<String, Object>> choices = (List<Map<String, Object>>) body.get("choices");
                if (choices != null && !choices.isEmpty()) {
                    Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
                    return (String) message.get("content");
                }
            }
        } catch (Exception e) {
            return "抱歉，AI服务暂时不可用，请稍后重试。错误：" + e.getMessage();
        }

        return "抱歉，无法处理您的请求，请稍后重试。";
    }

    /**
     * 获取或重新生成推荐文案。
     *
     * @param regenerate true=用户点击重新生成，强制按指定参数调用 LLM
     */
    public Map<String, Object> getScriptRecommendation(boolean regenerate, String persona, String audience, String product) {
        Long userId = SecurityUtils.getUserId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("options", ScriptRecommendPromptBuilder.buildOptionsMap());

        try {
            if (!regenerate) {
                Map<String, Object> last = loadLastRecommendation(userId);
                if (last != null) {
                    last.put("options", ScriptRecommendPromptBuilder.buildOptionsMap());
                    last.put("fromCache", true);
                    return last;
                }
            }

            Map<String, String> params = resolveParams(userId, regenerate, persona, audience, product);
            result.put("params", params);

            if (!regenerate) {
                Map<String, Object> cached = loadCachedRecommendation(userId, params);
                if (cached != null) {
                    cached.put("options", ScriptRecommendPromptBuilder.buildOptionsMap());
                    saveLastRecommendation(userId, cached);
                    return cached;
                }
            }

            List<Map<String, Object>> scripts = generateScriptsFromLLM(params);
            result.put("scripts", scripts);
            result.put("fromCache", false);
            cacheRecommendation(userId, params, result);
            return result;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成推荐文案失败 userId={}", userId, e);
            throw BusinessException.error(RECOMMEND_FAILED_MSG);
        }
    }

    private Map<String, String> resolveParams(Long userId, boolean regenerate, String persona, String audience, String product) {
        if (regenerate) {
            return validateParams(persona, audience, product);
        }
        return resolveDailyDefaultParams(userId);
    }

    private Map<String, String> resolveDailyDefaultParams(Long userId) {
        String today = getToday();
        String dailyKey = DAILY_PARAMS_KEY_PREFIX + userId + ":" + today;
        RBucket<String> dailyBucket = redissonClient.getBucket(dailyKey);
        String cachedParamsJson = dailyBucket.get();
        if (StrUtil.isNotBlank(cachedParamsJson)) {
            try {
                Map<String, String> cached = objectMapper.readValue(cachedParamsJson, Map.class);
                if (isValidParams(cached)) {
                    return cached;
                }
            } catch (Exception e) {
                log.warn("每日默认参数缓存解析失败 userId={}，将重新随机", userId, e);
            }
        }
        Map<String, String> params = randomPickDailyParams(userId);
        try {
            dailyBucket.set(objectMapper.writeValueAsString(params), CACHE_EXPIRE_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("每日默认参数写入缓存失败 userId={}", userId, e);
        }
        log.info("今日推荐默认参数 userId={} persona={} audience={} product={}",
                userId, params.get("persona"), params.get("audience"), params.get("product"));
        return params;
    }

    private Map<String, String> randomPickDailyParams(Long userId) {
        Random random = new Random(LocalDate.now().toEpochDay() ^ userId);
        Map<String, String> params = new LinkedHashMap<>();
        params.put("persona", ScriptRecommendPromptBuilder.PERSONA_OPTIONS.get(
                random.nextInt(ScriptRecommendPromptBuilder.PERSONA_OPTIONS.size())));
        params.put("audience", ScriptRecommendPromptBuilder.AUDIENCE_OPTIONS.get(
                random.nextInt(ScriptRecommendPromptBuilder.AUDIENCE_OPTIONS.size())));
        params.put("product", ScriptRecommendPromptBuilder.PRODUCT_OPTIONS.get(
                random.nextInt(ScriptRecommendPromptBuilder.PRODUCT_OPTIONS.size())));
        return params;
    }

    private static final int PARAM_MAX_LENGTH = 32;

    private Map<String, String> validateParams(String persona, String audience, String product) {
        if (StrUtil.hasBlank(persona, audience, product)) {
            throw new IllegalArgumentException("人设、受众、产品/主题均不能为空");
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("persona", normalizeParamValue(persona, ScriptRecommendPromptBuilder.PERSONA_OPTIONS, "人设"));
        params.put("audience", normalizeParamValue(audience, ScriptRecommendPromptBuilder.AUDIENCE_OPTIONS, "受众"));
        params.put("product", normalizeParamValue(product, ScriptRecommendPromptBuilder.PRODUCT_OPTIONS, "产品/主题"));
        return params;
    }

    private static String normalizeParamValue(String value, List<String> presets, String label) {
        String trimmed = value.trim();
        if (StrUtil.isBlank(trimmed)) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        if ("其它".equals(trimmed) || "自定义（点击输入）".equals(trimmed)) {
            throw new IllegalArgumentException("请填写具体的" + label);
        }
        if (presets.contains(trimmed)) {
            return trimmed;
        }
        if (trimmed.length() > PARAM_MAX_LENGTH) {
            throw new IllegalArgumentException(label + "长度不能超过 " + PARAM_MAX_LENGTH + " 个字符");
        }
        return trimmed;
    }

    private static boolean isValidParams(Map<String, String> params) {
        return params != null
                && isValidParamValue(params.get("persona"), ScriptRecommendPromptBuilder.PERSONA_OPTIONS)
                && isValidParamValue(params.get("audience"), ScriptRecommendPromptBuilder.AUDIENCE_OPTIONS)
                && isValidParamValue(params.get("product"), ScriptRecommendPromptBuilder.PRODUCT_OPTIONS);
    }

    private static boolean isValidParamValue(String value, List<String> presets) {
        if (StrUtil.isBlank(value) || "其它".equals(value.trim()) || "自定义（点击输入）".equals(value.trim())) {
            return false;
        }
        String trimmed = value.trim();
        if (presets.contains(trimmed)) {
            return true;
        }
        return trimmed.length() <= PARAM_MAX_LENGTH;
    }

    private String getToday() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
    }

    private String buildScriptsCacheKey(Long userId, Map<String, String> params) {
        return CACHE_KEY_PREFIX + userId + ":" + getToday() + ":"
                + params.get("persona") + ":" + params.get("audience") + ":" + params.get("product");
    }

    private String buildLastRecommendKey(Long userId) {
        return LAST_RECOMMEND_KEY_PREFIX + userId + ":" + getToday();
    }

    private Map<String, Object> loadLastRecommendation(Long userId) {
        RBucket<String> bucket = redissonClient.getBucket(buildLastRecommendKey(userId));
        String cachedData = bucket.get();
        if (StrUtil.isBlank(cachedData)) {
            return null;
        }
        try {
            Map<String, Object> cached = objectMapper.readValue(cachedData, Map.class);
            if (cached != null && cached.get("scripts") instanceof List<?> list && !list.isEmpty()) {
                return cached;
            }
        } catch (Exception e) {
            log.warn("用户最新推荐缓存解析失败 userId={}", userId, e);
        }
        return null;
    }

    private void saveLastRecommendation(Long userId, Map<String, Object> result) {
        try {
            RBucket<String> bucket = redissonClient.getBucket(buildLastRecommendKey(userId));
            bucket.set(objectMapper.writeValueAsString(result), CACHE_EXPIRE_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("用户最新推荐缓存写入失败 userId={}", userId, e);
        }
    }

    private Map<String, Object> loadCachedRecommendation(Long userId, Map<String, String> params) {
        RBucket<String> bucket = redissonClient.getBucket(buildScriptsCacheKey(userId, params));
        String cachedData = bucket.get();
        if (StrUtil.isBlank(cachedData)) {
            return null;
        }
        try {
            Map<String, Object> cached = objectMapper.readValue(cachedData, Map.class);
            if (cached != null && cached.get("scripts") instanceof List<?> list && !list.isEmpty()) {
                cached.put("fromCache", true);
                return cached;
            }
        } catch (Exception e) {
            log.warn("推荐文案缓存解析失败", e);
        }
        return null;
    }

    private void cacheRecommendation(Long userId, Map<String, String> params, Map<String, Object> result) {
        try {
            RBucket<String> bucket = redissonClient.getBucket(buildScriptsCacheKey(userId, params));
            bucket.set(objectMapper.writeValueAsString(result), CACHE_EXPIRE_HOURS, TimeUnit.HOURS);
            saveLastRecommendation(userId, result);
        } catch (Exception e) {
            log.warn("推荐文案写入缓存失败", e);
        }
    }

    private List<Map<String, Object>> generateScriptsFromLLM(Map<String, String> params) {
        String persona = params.get("persona");
        String audience = params.get("audience");
        String product = params.get("product");
        List<String> forbiddenHistory = loadRecentlyUsedHistoricalSubjects();
        StringBuilder systemPromptBuilder = new StringBuilder(ScriptRecommendPromptBuilder.buildSystemPrompt());
        appendAllKnowledgeSamples(systemPromptBuilder, KB_CLOSING_GENERATE);
        String systemPrompt = systemPromptBuilder.toString();
        String userPrompt = ScriptRecommendPromptBuilder.buildUserPrompt(persona, audience, product, forbiddenHistory);

        try {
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
            requestBody.put("temperature", 0.85);
            requestBody.put("max_tokens", 8000);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
            ResponseEntity<Map> response = restTemplate.exchange(endpoint, HttpMethod.POST, entity, Map.class);

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                List<Map<String, Object>> choices = (List<Map<String, Object>>) body.get("choices");
                if (choices != null && !choices.isEmpty()) {
                    Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
                    String content = (String) message.get("content");
                    List<Map<String, Object>> scripts = enrichScripts(
                            parseRecommendationResponse(content, params), params);
                    recordHistoricalSubjectsUsed(scripts);
                    return scripts;
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("LLM 生成推荐文案失败", e);
        }
        throw BusinessException.error(RECOMMEND_FAILED_MSG);
    }

    private List<Map<String, Object>> enrichScripts(List<Map<String, Object>> scripts, Map<String, String> params) {
        if (scripts == null || scripts.isEmpty()) {
            throw BusinessException.error(RECOMMEND_FAILED_MSG);
        }
        List<Map<String, Object>> enriched = new ArrayList<>();
        for (int i = 0; i < scripts.size(); i++) {
            Map<String, Object> script = new LinkedHashMap<>(scripts.get(i));
            script.putIfAbsent("id", String.valueOf(i + 1));
            script.putIfAbsent("type", "educational");
            script.put("persona", params.get("persona"));
            script.put("audience", params.get("audience"));
            script.put("product", params.get("product"));
            enriched.add(script);
        }
        return enriched;
    }

    /**
     * 金融保险口播文案合规与敏感词约束（推荐 / 改稿共用）。
     */
    private void appendComplianceAndSensitiveWordRules(StringBuilder prompt) {
        prompt.append("## 合规与敏感词约束（必须严格遵守）\n\n");
        prompt.append("### 禁止出现或等同表述\n");
        prompt.append("- 收益承诺类：保证收益、保本保息、稳赚不赔、无风险、躺赚、必涨、包赚、承诺返利、锁定未来收益\n");
        prompt.append("- 夸大绝对化：最好、第一、顶级、唯一、100%、绝对安全、永远、彻底解决、万无一失\n");
        prompt.append("- 不当诱导：今天不买就亏、错过再无、仅剩名额、不买就亏死、恐吓式诅咒\n");
        prompt.append("- 违规对比：贬低其他金融机构/产品、捏造数据、未经授权的竞品点名攻击\n");
        prompt.append("- 敏感违规：政治敏感、色情暴力、歧视侮辱、谣言、未经授权的公众人物、极端社会事件炒作\n");
        prompt.append("- 医疗夸大：包治百病、替代就医、夸大保健功效\n\n");
        prompt.append("### 利率、收益、产品条款\n");
        prompt.append("- 若提及利率、复利、分红等数字，须同时说明「以保险合同条款及公司公告为准」「历史/演示不代表未来」\n");
        prompt.append("- 不得将演示利率、历史结算写成确定可得收益；可用「合同约定」「产品条款载明」等合规表述\n");
        prompt.append("- 增额终身寿/年金等须强调「保障+长期规划」属性，避免写成理财产品推销\n\n");
        prompt.append("### 表述要求\n");
        prompt.append("- 语气专业克制，适合中国大陆金融保险短视频口播与平台审核\n");
        prompt.append("- 可用「资产配置、风险隔离、财富规划、合同约定权益」等合规用语\n");
        prompt.append("- 历史故事仅作类比启发，不得影射攻击现实人物或机构\n");
        prompt.append("- 输出前自检：若含上述禁用表述，必须改写为合规说法后再输出\n\n");
    }

    /** 读取近7天已用历史人物/事件，并清理过期记录 */
    private List<String> loadRecentlyUsedHistoricalSubjects() {
        RScoredSortedSet<String> usedSet = redissonClient.getScoredSortedSet(USED_HISTORY_KEY);
        long now = System.currentTimeMillis();
        long cutoff = now - TimeUnit.DAYS.toMillis(USED_HISTORY_DAYS);
        usedSet.removeRangeByScore(0, true, cutoff, false);
        Collection<String> recent = usedSet.valueRange(cutoff, true, (double) now, true);
        if (recent == null || recent.isEmpty()) {
            return List.of();
        }
        List<String> ordered = new ArrayList<>(recent);
        Collections.reverse(ordered);
        return ordered;
    }

    private void recordHistoricalSubjectsUsed(List<Map<String, Object>> scripts) {
        if (scripts == null || scripts.isEmpty()) {
            return;
        }
        List<String> subjects = extractHistoricalSubjects(scripts);
        if (subjects.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        long cutoff = now - TimeUnit.DAYS.toMillis(USED_HISTORY_DAYS);
        RScoredSortedSet<String> usedSet = redissonClient.getScoredSortedSet(USED_HISTORY_KEY);
        for (String subject : subjects) {
            usedSet.add(now, subject);
        }
        usedSet.removeRangeByScore(0, true, cutoff, false);
        log.info("推荐文案已记录历史人物/事件 usedCount={} subjects={}", subjects.size(), subjects);
    }

    private List<String> extractHistoricalSubjects(List<Map<String, Object>> scripts) {
        LinkedHashSet<String> subjects = new LinkedHashSet<>();
        for (Map<String, Object> script : scripts) {
            if (script == null) {
                continue;
            }
            Object raw = script.get("historicalSubject");
            if (raw != null && StrUtil.isNotBlank(raw.toString())) {
                subjects.add(normalizeHistoricalSubject(raw.toString()));
                continue;
            }
            Object title = script.get("title");
            if (title != null) {
                String fromTitle = inferHistoricalSubjectFromTitle(title.toString());
                if (StrUtil.isNotBlank(fromTitle)) {
                    subjects.add(fromTitle);
                }
            }
        }
        return new ArrayList<>(subjects);
    }

    private static String normalizeHistoricalSubject(String raw) {
        if (StrUtil.isBlank(raw)) {
            return "";
        }
        String s = raw.trim();
        s = s.replaceAll("(的故事|的事件|改革|变法|战争|事变|崩盘|危机)$", "");
        return s.trim();
    }

    /** 从标题推断历史人物/事件名（historicalSubject 缺失时的兜底） */
    private static String inferHistoricalSubjectFromTitle(String title) {
        if (StrUtil.isBlank(title)) {
            return "";
        }
        String t = title.trim();
        for (String sep : new String[]{"：", ":", "—", "-", "|", "｜"}) {
            int idx = t.indexOf(sep);
            if (idx > 0 && idx <= 12) {
                return normalizeHistoricalSubject(t.substring(0, idx));
            }
        }
        if (t.length() <= 10) {
            return normalizeHistoricalSubject(t);
        }
        return "";
    }

    private List<Map<String, Object>> parseRecommendationResponse(String content, Map<String, String> params) {
        try {
            String jsonStr = content;
            int start = content.indexOf("[");
            int end = content.lastIndexOf("]") + 1;
            if (start >= 0 && end > start) {
                jsonStr = content.substring(start, end);
            }

            List<Map<String, Object>> scripts = objectMapper.readValue(jsonStr, List.class);
            if (scripts == null || scripts.isEmpty()) {
                throw new IllegalStateException("推荐文案为空");
            }
            return scripts;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("推荐文案 JSON 解析失败", e);
            throw BusinessException.error(RECOMMEND_FAILED_MSG);
        }
    }

    private String buildSystemPrompt() {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一位专业的销售脚本编辑助手。你的任务是根据用户的修改意见，对原始脚本进行优化调整。\n\n");
        prompt.append("## 修改规则\n");
        prompt.append("1. 保持脚本的核心信息和逻辑结构\n");
        prompt.append("2. 根据用户的修改意见调整语气、长度、内容等\n");
        prompt.append("3. 输出格式要求：直接输出修改后的脚本内容，不要添加任何解释或说明\n");
        prompt.append("4. 确保修改后的脚本通顺、自然、适合口播\n\n");

        appendComplianceAndSensitiveWordRules(prompt);

        appendAllKnowledgeSamples(prompt, KB_CLOSING_MODIFY);

        return prompt.toString();
    }

    private String buildUserPrompt(String originalContent, String modificationRequest) {
        return String.format(
            "请根据以下修改意见，对原始脚本进行调整：\n\n" +
            "【原始脚本】\n%s\n\n" +
            "【修改意见】\n%s\n\n" +
            "【输出要求】\n" +
            "1. 直接输出修改后的脚本内容\n" +
            "2. 不要添加任何解释、说明或标记\n" +
            "3. 确保内容完整、通顺\n" +
            "4. 遵守合规要求：不得出现保证收益、绝对化、不当恐吓；利率/收益表述须符合保险合规",
            originalContent, modificationRequest
        );
    }

    public String getKnowledgeBaseInfo() {
        if (knowledgeBase == null) {
            return "知识库未加载";
        }
        return knowledgeBase.toString();
    }

    /**
     * 方案 C：销售垂直多轮问答（自由聊天 consult）。
     */
    public String chatConsult(List<Map<String, String>> history, String userMessage) {
        List<Map<String, Object>> messages = buildConsultMessages(history, userMessage);
        return callChatCompletions(messages, 0.7, 2000);
    }

    public List<Map<String, Object>> buildConsultMessages(
            List<Map<String, String>> history,
            String userMessage) {
        StringBuilder system = new StringBuilder();
        system.append("你是一位专业的中国大陆金融保险销售 AI 助手，负责解答产品、话术、合规相关问题。\n");
        system.append("回答应简洁、专业、分点表述；不得保证收益或使用绝对化用语。\n");
        system.append("严格依据用户问题作答，不要擅自假设或引入用户未提及的人设、受众或产品设定。\n");
        appendComplianceAndSensitiveWordRules(system);

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", system.toString()));
        if (history != null) {
            for (Map<String, String> turn : history) {
                if (turn == null || StrUtil.isBlank(turn.get("content"))) {
                    continue;
                }
                messages.add(Map.of(
                        "role", StrUtil.blankToDefault(turn.get("role"), "user"),
                        "content", turn.get("content")));
            }
        }
        messages.add(Map.of("role", "user", "content", userMessage));
        return messages;
    }

    public List<Map<String, Object>> buildModifyMessages(String originalContent, String modificationRequest) {
        return List.of(
                Map.of("role", "system", "content", buildSystemPrompt()),
                Map.of("role", "user", "content", buildUserPrompt(originalContent, modificationRequest)));
    }

    public List<Map<String, Object>> buildGenerateStreamMessages(String userMessage) {
        StringBuilder system = new StringBuilder();
        appendGenerateExpertBase(system);
        system.append("只输出口播正文，不要标题、不要 JSON、不要编号、不要解释说明。\n");

        String userPrompt = String.format("用户要求：%s\n请生成一条口播文案正文。", userMessage);

        return List.of(
                Map.of("role", "system", "content", system.toString()),
                Map.of("role", "user", "content", userPrompt));
    }

    public Flowable<String> streamChatCompletions(
            List<Map<String, Object>> messages,
            double temperature,
            int maxTokens,
            String logLabel) {
        if (llmArkService == null) {
            return Flowable.error(new IllegalStateException("销售创作台流式 LLM 未配置，请检查 llm.doubao.api-key"));
        }
        List<ChatMessage> chatMessages = new ArrayList<>();
        for (Map<String, Object> row : messages) {
            if (row == null) {
                continue;
            }
            String role = String.valueOf(row.get("role"));
            String content = String.valueOf(row.get("content"));
            if (StrUtil.isBlank(content)) {
                continue;
            }
            ChatMessageRole messageRole = switch (role) {
                case "system" -> ChatMessageRole.SYSTEM;
                case "assistant" -> ChatMessageRole.ASSISTANT;
                default -> ChatMessageRole.USER;
            };
            chatMessages.add(ChatMessage.builder().role(messageRole).content(content).build());
        }
        if (chatMessages.isEmpty()) {
            return Flowable.error(new IllegalArgumentException("LLM 消息不能为空"));
        }

        ChatCompletionRequest.Builder requestBuilder = ChatCompletionRequest.builder()
                .model(model)
                .messages(chatMessages);
        if (temperature >= 0) {
            requestBuilder.temperature(temperature);
        }
        if (maxTokens > 0) {
            requestBuilder.maxTokens(maxTokens);
        }
        ChatCompletionRequest request = requestBuilder.build();

        log.info(">>>> 销售创作台流式聊天 {}, model={}, messageCount={}", logLabel, model, chatMessages.size());
        return llmArkService.streamChatCompletion(request)
                .map(this::extractStreamDelta)
                .filter(StrUtil::isNotBlank);
    }

    private String extractStreamDelta(ChatCompletionChunk chunk) {
        if (chunk == null || chunk.getChoices() == null || chunk.getChoices().isEmpty()) {
            return null;
        }
        ChatCompletionChoice choice = chunk.getChoices().get(0);
        if (choice == null || choice.getMessage() == null) {
            return null;
        }
        Object content = choice.getMessage().getContent();
        return content != null ? content.toString() : null;
    }

    /**
     * 方案 C：对话内单条口播文案生成。
     */
    public Map<String, Object> chatGenerateOne(String userMessage) {
        StringBuilder system = new StringBuilder();
        appendGenerateExpertBase(system);
        system.append("输出必须是 JSON 对象，且只输出 JSON，格式：{\"title\":\"...\",\"content\":\"...\"}\n");

        String userPrompt = String.format("用户要求：%s\n请生成一条口播文案。", userMessage);

        String raw = callChatCompletions(List.of(
                Map.of("role", "system", "content", system.toString()),
                Map.of("role", "user", "content", userPrompt)), 0.85, 2500);

        Map<String, Object> parsed = tryParseJsonObject(raw);
        if (parsed != null && parsed.get("content") != null) {
            parsed.putIfAbsent("title", "AI 生成文案");
            parsed.putIfAbsent("type", "educational");
            return parsed;
        }
        Map<String, Object> fallback = new LinkedHashMap<>();
        fallback.put("title", "AI 生成文案");
        fallback.put("content", StrUtil.blankToDefault(raw, "抱歉，暂时无法生成文案，请稍后重试。"));
        fallback.put("type", "educational");
        return fallback;
    }

    private String callChatCompletions(List<Map<String, Object>> messages, double temperature, int maxTokens) {
        try {
            RestTemplate restTemplate = new RestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", model);
            requestBody.put("messages", messages);
            requestBody.put("temperature", temperature);
            requestBody.put("max_tokens", maxTokens);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
            ResponseEntity<Map> response = restTemplate.exchange(endpoint, HttpMethod.POST, entity, Map.class);
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                List<Map<String, Object>> choices = (List<Map<String, Object>>) body.get("choices");
                if (choices != null && !choices.isEmpty()) {
                    Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
                    return (String) message.get("content");
                }
            }
        } catch (Exception e) {
            log.error("LLM chat 调用失败", e);
        }
        return "抱歉，AI 服务暂时不可用，请稍后重试。";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> tryParseJsonObject(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            return objectMapper.readValue(trimmed.substring(start, end + 1), Map.class);
        } catch (Exception e) {
            return null;
        }
    }
}
