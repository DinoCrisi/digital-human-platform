package com.lingying.digitalhuman.web.service.salescreative;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeArchivePayload;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeMessageVo;
import com.lingying.digitalhuman.core.entity.SalesCreativeMessage;
import com.lingying.digitalhuman.core.entity.SalesCreativeSession;
import com.lingying.digitalhuman.core.entity.SalesRecommendBatch;
import com.lingying.digitalhuman.core.entity.SalesScriptItem;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.web.mapper.SalesCreativeMessageMapper;
import com.lingying.digitalhuman.web.mapper.SalesCreativeSessionMapper;
import com.lingying.digitalhuman.web.mapper.SalesRecommendBatchMapper;
import com.lingying.digitalhuman.web.mapper.SalesScriptItemMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

@Slf4j
@Service
public class SalesCreativeArchiveService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Value("${sales.creative.archive.key-prefix:sales-creative/archive}")
    private String archiveKeyPrefix;

    @Resource
    private SalesCreativeSessionMapper sessionMapper;
    @Resource
    private SalesCreativeMessageMapper messageMapper;
    @Resource
    private SalesRecommendBatchMapper batchMapper;
    @Resource
    private SalesScriptItemMapper scriptItemMapper;
    @Resource
    private OssService ossService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<SalesCreativeMessageVo> loadMessagesFromArchive(SalesCreativeSession session) {
        if (StrUtil.isBlank(session.getOssArchiveKey())) {
            return List.of();
        }
        try {
            byte[] compressed = ossService.downloadObjectBytes(session.getOssArchiveKey());
            byte[] jsonBytes = gunzip(compressed);
            SalesCreativeArchivePayload payload = objectMapper.readValue(jsonBytes, SalesCreativeArchivePayload.class);
            return convertArchiveMessages(payload);
        } catch (Exception e) {
            log.error("读取 OSS 归档失败 sessionId={}", session.getId(), e);
            return List.of();
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void archiveSession(SalesCreativeSession session) {
        if (!SalesCreativePersistenceService.ARCHIVE_HOT.equals(session.getArchiveStatus())) {
            return;
        }
        sessionMapper.update(null, new LambdaUpdateWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getId, session.getId())
                .eq(SalesCreativeSession::getArchiveStatus, SalesCreativePersistenceService.ARCHIVE_HOT)
                .set(SalesCreativeSession::getArchiveStatus, "archiving"));

        try {
            SalesCreativeArchivePayload payload = buildPayload(session);
            byte[] json = objectMapper.writeValueAsBytes(payload);
            byte[] compressed = gzip(json);
            String checksum = sha256Hex(compressed);
            String objectKey = archiveKeyPrefix + "/" + session.getUserId() + "/" + session.getId() + "/v1.json.gz";
            String url = ossService.uploadBytes(compressed, objectKey, "application/gzip");

            messageMapper.delete(new LambdaQueryWrapper<SalesCreativeMessage>()
                    .eq(SalesCreativeMessage::getSessionId, session.getId()));
            scriptItemMapper.delete(new LambdaQueryWrapper<SalesScriptItem>()
                    .eq(SalesScriptItem::getSessionId, session.getId()));
            batchMapper.delete(new LambdaQueryWrapper<SalesRecommendBatch>()
                    .eq(SalesRecommendBatch::getSessionId, session.getId()));

            sessionMapper.update(null, new LambdaUpdateWrapper<SalesCreativeSession>()
                    .eq(SalesCreativeSession::getId, session.getId())
                    .set(SalesCreativeSession::getArchiveStatus, SalesCreativePersistenceService.ARCHIVE_ARCHIVED)
                    .set(SalesCreativeSession::getOssArchiveKey, objectKey)
                    .set(SalesCreativeSession::getOssArchiveUrl, url)
                    .set(SalesCreativeSession::getArchiveChecksum, checksum)
                    .set(SalesCreativeSession::getArchivedAt, LocalDateTime.now())
                    .set(SalesCreativeSession::getMessageCount, payload.getMessages() != null ? payload.getMessages().size() : 0));
            log.info("销售创作台会话已归档 sessionId={} objectKey={}", session.getId(), objectKey);
        } catch (Exception e) {
            sessionMapper.update(null, new LambdaUpdateWrapper<SalesCreativeSession>()
                    .eq(SalesCreativeSession::getId, session.getId())
                    .set(SalesCreativeSession::getArchiveStatus, SalesCreativePersistenceService.ARCHIVE_HOT));
            throw new RuntimeException("归档销售创作台会话失败 sessionId=" + session.getId(), e);
        }
    }

    public List<SalesCreativeSession> findIdleHotSessions(LocalDateTime cutoff) {
        return sessionMapper.selectList(new LambdaQueryWrapper<SalesCreativeSession>()
                .eq(SalesCreativeSession::getArchiveStatus, SalesCreativePersistenceService.ARCHIVE_HOT)
                .gt(SalesCreativeSession::getMessageCount, 0)
                .lt(SalesCreativeSession::getLastAccessAt, cutoff)
                .lt(SalesCreativeSession::getLastMessageAt, cutoff));
    }

    private SalesCreativeArchivePayload buildPayload(SalesCreativeSession session) throws Exception {
        SalesCreativeArchivePayload payload = new SalesCreativeArchivePayload();
        Map<String, Object> sessionMap = new LinkedHashMap<>();
        sessionMap.put("id", session.getId());
        sessionMap.put("userId", session.getUserId());
        sessionMap.put("bizDate", session.getBizDate() != null ? session.getBizDate().toString() : null);
        sessionMap.put("title", session.getTitle());
        sessionMap.put("lastParamsJson", session.getLastParamsJson());
        payload.setSession(sessionMap);

        List<SalesRecommendBatch> batches = batchMapper.selectList(new LambdaQueryWrapper<SalesRecommendBatch>()
                .eq(SalesRecommendBatch::getSessionId, session.getId()));
        payload.setBatches(batches.stream().map(this::toMap).toList());

        List<SalesScriptItem> items = scriptItemMapper.selectList(new LambdaQueryWrapper<SalesScriptItem>()
                .eq(SalesScriptItem::getSessionId, session.getId()));
        payload.setScriptItems(items.stream().map(this::toMap).toList());

        List<SalesCreativeMessage> messages = messageMapper.selectList(new LambdaQueryWrapper<SalesCreativeMessage>()
                .eq(SalesCreativeMessage::getSessionId, session.getId())
                .orderByAsc(SalesCreativeMessage::getSeq));
        payload.setMessages(messages.stream().map(this::toMap).toList());
        return payload;
    }

    private List<SalesCreativeMessageVo> convertArchiveMessages(SalesCreativeArchivePayload payload) {
        if (payload.getMessages() == null) {
            return List.of();
        }
        Map<Long, Map<String, Object>> scriptById = new LinkedHashMap<>();
        if (payload.getScriptItems() != null) {
            for (Map<String, Object> item : payload.getScriptItems()) {
                Object id = item.get("id");
                if (id != null) {
                    scriptById.put(Long.valueOf(String.valueOf(id)), item);
                }
            }
        }
        List<SalesCreativeMessageVo> result = new ArrayList<>();
        for (Map<String, Object> row : payload.getMessages()) {
            SalesCreativeMessageVo vo = new SalesCreativeMessageVo();
            vo.setId(String.valueOf(row.get("id")));
            vo.setRole(String.valueOf(row.get("role")));
            vo.setSection(String.valueOf(row.get("section")));
            vo.setKind(String.valueOf(row.get("kind")));
            vo.setContent(row.get("content") != null ? String.valueOf(row.get("content")) : null);
            vo.setIntent(row.get("intent") != null ? String.valueOf(row.get("intent")) : null);
            Object createdAt = row.get("createdAt");
            if (createdAt != null) {
                vo.setTimestamp(String.valueOf(createdAt));
            }
            Object scriptItemId = row.get("scriptItemId");
            if (scriptItemId != null) {
                Map<String, Object> item = scriptById.get(Long.valueOf(String.valueOf(scriptItemId)));
                if (item != null) {
                    Map<String, Object> script = new LinkedHashMap<>();
                    script.put("id", String.valueOf(item.get("id")));
                    script.put("title", item.get("title"));
                    script.put("content", item.get("content"));
                    script.put("type", item.get("scriptType"));
                    if (item.get("architectureName") != null) {
                        script.put("architectureName", item.get("architectureName"));
                    }
                    vo.setScript(script);
                }
            }
            result.add(vo);
        }
        return result;
    }

    private Map<String, Object> toMap(SalesRecommendBatch batch) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", batch.getId());
        map.put("persona", batch.getPersona());
        map.put("audience", batch.getAudience());
        map.put("product", batch.getProduct());
        map.put("source", batch.getSource());
        map.put("fromCache", batch.getFromCache());
        map.put("createdAt", batch.getCreatedAt() != null ? batch.getCreatedAt().format(TS_FMT) : null);
        return map;
    }

    private Map<String, Object> toMap(SalesScriptItem item) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", item.getId());
        map.put("batchId", item.getBatchId());
        map.put("title", item.getTitle());
        map.put("content", item.getContent());
        map.put("scriptType", item.getScriptType());
        map.put("architectureName", item.getArchitectureName());
        map.put("origin", item.getOrigin());
        map.put("parentItemId", item.getParentItemId());
        map.put("createdAt", item.getCreatedAt() != null ? item.getCreatedAt().format(TS_FMT) : null);
        return map;
    }

    private Map<String, Object> toMap(SalesCreativeMessage msg) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", msg.getId());
        map.put("seq", msg.getSeq());
        map.put("section", msg.getSection());
        map.put("kind", msg.getKind());
        map.put("role", msg.getRole());
        map.put("content", msg.getContent());
        map.put("scriptItemId", msg.getScriptItemId());
        map.put("batchId", msg.getBatchId());
        map.put("intent", msg.getIntent());
        map.put("createdAt", msg.getCreatedAt() != null ? msg.getCreatedAt().format(TS_FMT) : null);
        return map;
    }

    private static byte[] gzip(byte[] input) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(baos)) {
            gzip.write(input);
        }
        return baos.toByteArray();
    }

    private static byte[] gunzip(byte[] compressed) throws Exception {
        try (java.util.zip.GZIPInputStream gzip = new java.util.zip.GZIPInputStream(
                new java.io.ByteArrayInputStream(compressed));
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            gzip.transferTo(baos);
            return baos.toByteArray();
        }
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }
}
