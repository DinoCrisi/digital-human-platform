package com.lingying.digitalhuman.web.service.salescreative;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeDayHistoryVo;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeMessageVo;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeSessionViewVo;
import com.lingying.digitalhuman.core.entity.SalesCreativeMessage;
import com.lingying.digitalhuman.core.entity.SalesCreativeSession;
import com.lingying.digitalhuman.core.entity.SalesRecommendBatch;
import com.lingying.digitalhuman.core.entity.SalesScriptItem;
import com.lingying.digitalhuman.web.mapper.SalesCreativeMessageMapper;
import com.lingying.digitalhuman.web.mapper.SalesCreativeSessionMapper;
import com.lingying.digitalhuman.web.mapper.SalesRecommendBatchMapper;
import com.lingying.digitalhuman.web.mapper.SalesScriptItemMapper;
import com.lingying.digitalhuman.web.service.ScriptRecommendPromptBuilder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class SalesCreativePersistenceService {

    public static final String ARCHIVE_HOT = "hot";
    public static final String ARCHIVE_ARCHIVED = "archived";
    public static final String SECTION_RECOMMENDATION = "recommendation";
    public static final String SECTION_CHAT = "chat";

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Resource
    private SalesCreativeSessionMapper sessionMapper;
    @Resource
    private SalesCreativeMessageMapper messageMapper;
    @Resource
    private SalesRecommendBatchMapper batchMapper;
    @Resource
    private SalesScriptItemMapper scriptItemMapper;
    @Resource
    private SalesCreativeArchiveService archiveService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public SalesCreativeSession getOrCreateTodaySession(Long userId) {
        LocalDate today = LocalDate.now();
        SalesCreativeSession existing = sessionMapper.selectOne(new LambdaQueryWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getUserId, userId)
                .eq(SalesCreativeSession::getBizDate, today)
                .eq(SalesCreativeSession::getArchiveStatus, ARCHIVE_HOT)
                .last("LIMIT 1"));
        if (existing != null) {
            touchAccess(existing.getId());
            return existing;
        }
        SalesCreativeSession session = new SalesCreativeSession();
        session.setUserId(userId);
        session.setBizDate(today);
        session.setTitle("销售创作 " + today);
        session.setArchiveStatus(ARCHIVE_HOT);
        session.setMessageCount(0);
        session.setLastAccessAt(LocalDateTime.now());
        sessionMapper.insert(session);
        return session;
    }

    public SalesCreativeSession requireHotSession(Long sessionId, Long userId) {
        SalesCreativeSession session = sessionMapper.selectById(sessionId);
        if (session == null || !Objects.equals(session.getUserId(), userId)) {
            throw BusinessException.error("会话不存在或无权访问");
        }
        if (ARCHIVE_ARCHIVED.equals(session.getArchiveStatus())) {
            throw BusinessException.error("会话已归档，当前为只读状态");
        }
        return session;
    }

    public void touchAccess(Long sessionId) {
        sessionMapper.update(null, new LambdaUpdateWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getId, sessionId)
                .set(SalesCreativeSession::getLastAccessAt, LocalDateTime.now()));
    }

    public SalesCreativeSessionViewVo loadSessionView(Long userId, Long sessionId) {
        SalesCreativeSession session;
        if (sessionId != null) {
            session = sessionMapper.selectById(sessionId);
            if (session == null || !Objects.equals(session.getUserId(), userId)) {
                throw BusinessException.error("会话不存在或无权访问");
            }
        } else {
            session = getOrCreateTodaySession(userId);
        }
        touchAccess(session.getId());

        SalesCreativeSessionViewVo view = new SalesCreativeSessionViewVo();
        view.setSessionId(String.valueOf(session.getId()));
        view.setBizDate(session.getBizDate().toString());
        view.setHasPreviousDay(hasPreviousDayWithContent(userId, session.getBizDate()));
        view.setArchiveStatus(session.getArchiveStatus());
        view.setReadOnly(ARCHIVE_ARCHIVED.equals(session.getArchiveStatus()));
        view.setParams(parseParamsJson(session.getLastParamsJson()));
        view.setOptions(ScriptRecommendPromptBuilder.buildOptionsMap());

        if (ARCHIVE_ARCHIVED.equals(session.getArchiveStatus())) {
            view.setMessages(archiveService.loadMessagesFromArchive(session));
        } else {
            view.setMessages(loadHotMessages(session.getId()));
        }
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public List<SalesCreativeMessageVo> persistRecommendBatch(
            SalesCreativeSession session,
            Map<String, Object> result,
            String source,
            boolean isRegenerate) {

        Map<String, String> params = castParams(result.get("params"));
        if (params == null || params.isEmpty()) {
            params = new LinkedHashMap<>();
        }
        try {
            session.setLastParamsJson(objectMapper.writeValueAsString(params));
        } catch (Exception e) {
            log.warn("序列化参数失败 sessionId={}", session.getId(), e);
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> scripts = (List<Map<String, Object>>) result.get("scripts");
        if (scripts == null || scripts.isEmpty()) {
            return loadHotMessages(session.getId());
        }

        boolean fromCache = Boolean.TRUE.equals(result.get("fromCache"));
        SalesRecommendBatch batch = new SalesRecommendBatch();
        batch.setSessionId(session.getId());
        batch.setUserId(session.getUserId());
        batch.setPersona(params.getOrDefault("persona", ""));
        batch.setAudience(params.getOrDefault("audience", ""));
        batch.setProduct(params.getOrDefault("product", ""));
        batch.setSource(source);
        batch.setFromCache(fromCache ? 1 : 0);
        batchMapper.insert(batch);

        String intro = buildIntroText(params, scripts.size(), isRegenerate, fromCache);
        SalesCreativeMessage introMsg = insertAssistantText(session, SECTION_RECOMMENDATION, intro, batch.getId(), "recommend");

        List<SalesCreativeMessageVo> created = new ArrayList<>();
        created.add(toVo(introMsg, null));

        for (int i = 0; i < scripts.size(); i++) {
            Map<String, Object> scriptMap = scripts.get(i);
            SalesScriptItem item = insertScriptItem(session, batch.getId(), scriptMap, "recommend", null);
            SalesCreativeMessage scriptMsg = insertScriptMessage(session, SECTION_RECOMMENDATION, item, batch.getId(), "script", "recommend");
            created.add(toVo(scriptMsg, item));
        }

        String footer = "如需调整参数，请在上方下拉框切换后点击「重新生成」；如需改稿或提问，请在下方输入框发送。";
        SalesCreativeMessage footerMsg = insertAssistantText(session, SECTION_RECOMMENDATION, footer, batch.getId(), "recommend");
        created.add(toVo(footerMsg, null));

        sessionMapper.update(null, new LambdaUpdateWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getId, session.getId())
                .set(SalesCreativeSession::getLastParamsJson, session.getLastParamsJson())
                .set(SalesCreativeSession::getLastMessageAt, LocalDateTime.now())
                .set(SalesCreativeSession::getUpdatedAt, LocalDateTime.now()));

        return loadHotMessages(session.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public StreamChatPersistResult persistStreamChatReply(
            Long sessionId,
            Long userId,
            String intent,
            String userMessage,
            Long parentScriptItemId,
            String parentTitle,
            Map<String, String> params,
            String aiContent) {

        SalesCreativeSession session = requireHotSession(sessionId, userId);
        String trimmed = StrUtil.blankToDefault(aiContent, "").trim();
        if (StrUtil.isBlank(trimmed)) {
            trimmed = "抱歉，AI 暂时无法生成有效回复，请稍后重试。";
        }

        SalesCreativeMessageVo reply;
        String modifiedScript = null;
        String finalIntent = intent;

        switch (intent) {
            case "modify" -> {
                SalesScriptItem parent = parentScriptItemId != null
                        ? getScriptItem(parentScriptItemId, userId)
                        : null;
                String explanation = String.format("已根据您的要求\"%s\"对脚本进行了调整。", userMessage);
                reply = saveModifiedScript(
                        session,
                        parent,
                        parentTitle,
                        trimmed,
                        explanation,
                        "modify");
                modifiedScript = trimmed;
            }
            case "generate" -> {
                reply = saveInlineScript(
                        session,
                        "AI 生成文案",
                        trimmed,
                        "已根据您的要求生成一条口播文案：",
                        null);
            }
            default -> {
                finalIntent = "consult";
                reply = saveAssistantText(session, trimmed, "consult");
            }
        }

        List<SalesCreativeMessageVo> messages = loadHotMessages(session.getId());
        return new StreamChatPersistResult(finalIntent, messages, reply, modifiedScript);
    }

    @Transactional(rollbackFor = Exception.class)
    public SalesCreativeMessageVo saveUserChatMessage(SalesCreativeSession session, String content) {
        SalesCreativeMessage msg = new SalesCreativeMessage();
        msg.setSessionId(session.getId());
        msg.setUserId(session.getUserId());
        msg.setSeq(nextSeq(session.getId()));
        msg.setSection(SECTION_CHAT);
        msg.setKind("text");
        msg.setRole("user");
        msg.setContent(content);
        fillInsertDefaults(msg);
        messageMapper.insert(msg);
        bumpSessionCounters(session.getId());
        return toVo(msg, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public SalesCreativeMessageVo saveAssistantText(SalesCreativeSession session, String content, String intent) {
        SalesCreativeMessage msg = insertAssistantText(session, SECTION_CHAT, content, null, intent);
        return toVo(msg, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public SalesCreativeMessageVo saveModifiedScript(
            SalesCreativeSession session,
            SalesScriptItem parent,
            String title,
            String content,
            String explanation,
            String intent) {

        SalesScriptItem item = new SalesScriptItem();
        item.setSessionId(session.getId());
        item.setUserId(session.getUserId());
        item.setTitle(StrUtil.blankToDefault(title, "修改后的文案"));
        item.setContent(content);
        item.setScriptType(parent != null ? parent.getScriptType() : "educational");
        item.setArchitectureName(parent != null ? parent.getArchitectureName() : null);
        item.setOrigin("modified");
        item.setParentItemId(parent != null ? parent.getId() : null);
        scriptItemMapper.insert(item);

        SalesCreativeMessage card = insertScriptMessage(session, SECTION_CHAT, item, null, "modified", intent);
        card.setContent(explanation);
        messageMapper.updateById(card);
        return toVo(card, item);
    }

    @Transactional(rollbackFor = Exception.class)
    public SalesCreativeMessageVo saveInlineScript(
            SalesCreativeSession session,
            String title,
            String content,
            String hint,
            Map<String, String> params) {

        Map<String, Object> scriptMap = new LinkedHashMap<>();
        scriptMap.put("title", title);
        scriptMap.put("content", content);
        scriptMap.put("type", "educational");
        if (params != null) {
            scriptMap.put("persona", params.get("persona"));
            scriptMap.put("audience", params.get("audience"));
            scriptMap.put("product", params.get("product"));
        }
        SalesScriptItem item = insertScriptItem(session, null, scriptMap, "inline", null);
        if (StrUtil.isNotBlank(hint)) {
            insertAssistantText(session, SECTION_CHAT, hint, null, "generate");
        }
        SalesCreativeMessage card = insertScriptMessage(session, SECTION_CHAT, item, null, "script-inline", "generate");
        return toVo(card, item);
    }

    public SalesScriptItem getScriptItem(Long scriptItemId, Long userId) {
        if (scriptItemId == null) {
            return null;
        }
        SalesScriptItem item = scriptItemMapper.selectById(scriptItemId);
        if (item == null || !Objects.equals(item.getUserId(), userId)) {
            return null;
        }
        return item;
    }

    public List<Map<String, String>> loadChatHistoryForLlm(Long sessionId, int limit) {
        List<SalesCreativeMessage> rows = messageMapper.selectList(new LambdaQueryWrapper<SalesCreativeMessage>()
                .eq(SalesCreativeMessage::getSessionId, sessionId)
                .eq(SalesCreativeMessage::getSection, SECTION_CHAT)
                .eq(SalesCreativeMessage::getKind, "text")
                .orderByDesc(SalesCreativeMessage::getSeq)
                .last("LIMIT " + limit));
        List<Map<String, String>> history = new ArrayList<>();
        for (int i = rows.size() - 1; i >= 0; i--) {
            SalesCreativeMessage row = rows.get(i);
            if (StrUtil.isBlank(row.getContent())) {
                continue;
            }
            Map<String, String> turn = new LinkedHashMap<>();
            turn.put("role", row.getRole());
            turn.put("content", row.getContent());
            history.add(turn);
        }
        return history;
    }

    public List<Map<String, Object>> extractScriptsFromMessages(List<SalesCreativeMessageVo> messages) {
        List<Map<String, Object>> scripts = new ArrayList<>();
        if (messages == null) {
            return scripts;
        }
        for (SalesCreativeMessageVo message : messages) {
            if ("script".equals(message.getKind()) && message.getScript() != null) {
                scripts.add(message.getScript());
            }
        }
        return scripts;
    }

    public List<SalesCreativeMessageVo> loadHotMessages(Long sessionId) {
        List<SalesCreativeMessage> rows = messageMapper.selectList(new LambdaQueryWrapper<SalesCreativeMessage>()
                .eq(SalesCreativeMessage::getSessionId, sessionId)
                .orderByAsc(SalesCreativeMessage::getSeq));

        List<Long> scriptIds = rows.stream()
                .map(SalesCreativeMessage::getScriptItemId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        Map<Long, SalesScriptItem> scriptMap = scriptIds.isEmpty()
                ? Map.of()
                : scriptItemMapper.selectBatchIds(scriptIds).stream()
                .collect(Collectors.toMap(SalesScriptItem::getId, Function.identity()));

        List<SalesCreativeMessageVo> result = new ArrayList<>();
        for (SalesCreativeMessage row : rows) {
            SalesScriptItem item = row.getScriptItemId() != null ? scriptMap.get(row.getScriptItemId()) : null;
            result.add(toVo(row, item));
        }
        return result;
    }

    private SalesCreativeMessage insertAssistantText(
            SalesCreativeSession session,
            String section,
            String content,
            Long batchId,
            String intent) {
        SalesCreativeMessage msg = new SalesCreativeMessage();
        msg.setSessionId(session.getId());
        msg.setUserId(session.getUserId());
        msg.setSeq(nextSeq(session.getId()));
        msg.setSection(section);
        msg.setKind("text");
        msg.setRole("assistant");
        msg.setContent(content);
        msg.setBatchId(batchId);
        msg.setIntent(intent);
        fillInsertDefaults(msg);
        messageMapper.insert(msg);
        bumpSessionCounters(session.getId());
        return msg;
    }

    private SalesCreativeMessage insertScriptMessage(
            SalesCreativeSession session,
            String section,
            SalesScriptItem item,
            Long batchId,
            String kind,
            String intent) {
        SalesCreativeMessage msg = new SalesCreativeMessage();
        msg.setSessionId(session.getId());
        msg.setUserId(session.getUserId());
        msg.setSeq(nextSeq(session.getId()));
        msg.setSection(section);
        msg.setKind(kind);
        msg.setRole("assistant");
        msg.setScriptItemId(item.getId());
        msg.setBatchId(batchId);
        msg.setIntent(intent);
        fillInsertDefaults(msg);
        messageMapper.insert(msg);
        bumpSessionCounters(session.getId());
        return msg;
    }

    private SalesScriptItem insertScriptItem(
            SalesCreativeSession session,
            Long batchId,
            Map<String, Object> scriptMap,
            String origin,
            Long parentItemId) {
        SalesScriptItem item = new SalesScriptItem();
        item.setSessionId(session.getId());
        item.setBatchId(batchId);
        item.setUserId(session.getUserId());
        item.setTitle(asString(scriptMap.get("title")));
        item.setContent(asString(scriptMap.get("content")));
        item.setScriptType(asString(scriptMap.get("type")));
        item.setArchitectureName(asString(scriptMap.get("architectureName")));
        item.setOrigin(origin);
        item.setParentItemId(parentItemId);
        fillInsertDefaults(item);
        scriptItemMapper.insert(item);
        return item;
    }

    private void fillInsertDefaults(SalesCreativeMessage msg) {
        LocalDateTime now = LocalDateTime.now();
        if (msg.getCreatedAt() == null) {
            msg.setCreatedAt(now);
        }
        if (msg.getUpdatedAt() == null) {
            msg.setUpdatedAt(now);
        }
        if (msg.getIsDeleted() == null) {
            msg.setIsDeleted(0);
        }
    }

    private void fillInsertDefaults(SalesScriptItem item) {
        LocalDateTime now = LocalDateTime.now();
        if (item.getCreatedAt() == null) {
            item.setCreatedAt(now);
        }
        if (item.getUpdatedAt() == null) {
            item.setUpdatedAt(now);
        }
        if (item.getIsDeleted() == null) {
            item.setIsDeleted(0);
        }
    }

    private int nextSeq(Long sessionId) {
        SalesCreativeMessage last = messageMapper.selectOne(new LambdaQueryWrapper<SalesCreativeMessage>()
                .eq(SalesCreativeMessage::getSessionId, sessionId)
                .orderByDesc(SalesCreativeMessage::getSeq)
                .last("LIMIT 1"));
        return last == null ? 1 : last.getSeq() + 1;
    }

    private void bumpSessionCounters(Long sessionId) {
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<SalesCreativeMessage>()
                .eq(SalesCreativeMessage::getSessionId, sessionId));
        sessionMapper.update(null, new LambdaUpdateWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getId, sessionId)
                .set(SalesCreativeSession::getMessageCount, count.intValue())
                .set(SalesCreativeSession::getLastMessageAt, LocalDateTime.now())
                .set(SalesCreativeSession::getLastAccessAt, LocalDateTime.now()));
    }

    private String buildIntroText(Map<String, String> params, int size, boolean isRegenerate, boolean fromCache) {
        String paramText = String.format("人设：%s · 受众：%s · 产品/主题：%s",
                params.getOrDefault("persona", ""),
                params.getOrDefault("audience", ""),
                params.getOrDefault("product", ""));
        if (isRegenerate) {
            return String.format("已按【%s】为您重新生成 %d 条口播文案，请查阅：", paramText, size);
        }
        if (fromCache) {
            return String.format("欢迎回来！以下是今日为您准备的 %d 条口播文案推荐（%s），可直接使用或引用修改。", size, paramText);
        }
        return String.format("您好！我是您的销售 AI 助手。已按【%s】为您生成 %d 条口播文案推荐，请查阅：", paramText, size);
    }

    private SalesCreativeMessageVo toVo(SalesCreativeMessage msg, SalesScriptItem item) {
        SalesCreativeMessageVo vo = new SalesCreativeMessageVo();
        vo.setId(String.valueOf(msg.getId()));
        vo.setRole(msg.getRole());
        vo.setSection(msg.getSection());
        vo.setKind(msg.getKind());
        vo.setContent(msg.getContent());
        vo.setIntent(msg.getIntent());
        if (msg.getCreatedAt() != null) {
            vo.setTimestamp(msg.getCreatedAt().format(TS_FMT));
        }
        if (item != null) {
            Map<String, Object> script = new LinkedHashMap<>();
            script.put("id", String.valueOf(item.getId()));
            script.put("title", item.getTitle());
            script.put("content", item.getContent());
            script.put("type", item.getScriptType());
            if (StrUtil.isNotBlank(item.getArchitectureName())) {
                script.put("architectureName", item.getArchitectureName());
            }
            vo.setScript(script);
        }
        return vo;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> castParams(Object paramsObj) {
        if (paramsObj instanceof Map<?, ?> map) {
            Map<String, String> params = new LinkedHashMap<>();
            map.forEach((k, v) -> params.put(String.valueOf(k), v == null ? "" : String.valueOf(v)));
            return params;
        }
        return null;
    }

    public Map<String, String> parseSessionParams(SalesCreativeSession session) {
        return parseParamsJson(session != null ? session.getLastParamsJson() : null);
    }

    /**
     * 加载 beforeDate 之前最近一个有内容的会话（推荐 + 聊天，跳过空会话日期）。
     */
    public SalesCreativeDayHistoryVo loadPreviousDayHistory(Long userId, LocalDate beforeDate) {
        LocalDate cursor = beforeDate;
        SalesCreativeSession session;
        while ((session = findLatestSessionBefore(userId, cursor)) != null) {
            List<SalesCreativeMessageVo> dayMessages = loadSessionMessagesForHistory(session);
            if (!dayMessages.isEmpty()) {
                SalesCreativeDayHistoryVo vo = new SalesCreativeDayHistoryVo();
                vo.setBizDate(session.getBizDate().toString());
                vo.setSessionId(String.valueOf(session.getId()));
                vo.setMessages(dayMessages);
                vo.setHasMore(hasPreviousDayWithContent(userId, session.getBizDate()));
                return vo;
            }
            cursor = session.getBizDate();
        }
        return null;
    }

    private boolean hasPreviousDayWithContent(Long userId, LocalDate beforeDate) {
        LocalDate cursor = beforeDate;
        SalesCreativeSession session;
        while ((session = findLatestSessionBefore(userId, cursor)) != null) {
            if (!loadSessionMessagesForHistory(session).isEmpty()) {
                return true;
            }
            cursor = session.getBizDate();
        }
        return false;
    }

    private SalesCreativeSession findLatestSessionBefore(Long userId, LocalDate beforeDate) {
        return sessionMapper.selectOne(new LambdaQueryWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getUserId, userId)
                .lt(SalesCreativeSession::getBizDate, beforeDate)
                .orderByDesc(SalesCreativeSession::getBizDate)
                .last("LIMIT 1"));
    }

    private List<SalesCreativeMessageVo> loadSessionMessagesForHistory(SalesCreativeSession session) {
        if (ARCHIVE_ARCHIVED.equals(session.getArchiveStatus())) {
            List<SalesCreativeMessageVo> archived = archiveService.loadMessagesFromArchive(session);
            return archived != null ? archived : List.of();
        }
        return loadHotMessages(session.getId());
    }

    private Map<String, String> parseParamsJson(String json) {
        if (StrUtil.isBlank(json)) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private static String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    public record StreamChatPersistResult(
            String intent,
            List<SalesCreativeMessageVo> messages,
            SalesCreativeMessageVo reply,
            String modifiedScript) {
    }
}
