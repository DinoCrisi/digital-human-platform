package com.lingying.digitalhuman.common.sse;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SSE连接管理
 *
 * @since: 2026/5/6
 */
@Slf4j
@Component
public class SseSessionManager {

    /**
     * 1. 存放当前节点建立的 SSE 连接
     * Key: id (连接的唯一标识, 例如 taskId 或具体的 channelId)
     * Value: SseEmitter
     */
    private static final Map<String, SseEmitter> SESSION_MAP = new ConcurrentHashMap<>();

    /**
     * 2. 存放 用户ID -> 多个连接ID 的关联关系 (用于根据 userId 批量发送消息)
     * Key: userId
     * Value: 属于该用户的所有连接 id 集合
     */
    private static final Map<String, Set<String>> USER_SESSION_MAP = new ConcurrentHashMap<>();

    /**
     * 3. 反向映射：存放 连接ID -> 用户ID (方便在连接断开时，快速清理 USER_SESSION_MAP 中的数据)
     * Key: id (连接的唯一标识)
     * Value: userId
     */
    private static final Map<String, String> SESSION_USER_MAP = new ConcurrentHashMap<>();

    /**
     * 创建并保存 SSE 连接 (无用户关联的场景)
     *
     * @param id 连接 ID
     * @return SseEmitter 实例
     */
    public SseEmitter connect(String id) {
        return connect(null, id);
    }

    /**
     * 创建并保存 SSE 连接 (关联用户ID的场景)
     *
     * @param userId 用户 ID (如果传入，则建立用户与连接的关联)
     * @param id     连接 ID
     * @return SseEmitter 实例
     */
    public SseEmitter connect(String userId, String id) {
        completeExistingIfPresent(id);

        // 【关键修改】：不使用 0L。某些 Tomcat/Spring 版本会忽略 0L 从而退化为 30 秒默认超时。
        // 这里明确指定一个极长的超时时间，例如 24 小时 (86400000 毫秒)。
        SseEmitter emitter = new SseEmitter(86400000L);

        // 注册生命周期回调函数
        emitter.onCompletion(() -> {
            log.info(">>>> SSE 连接正常结束, id: {}", id);
            remove(id, emitter);
        });

        emitter.onTimeout(() -> {
            log.warn(">>>> SSE 连接超时, id: {}", id);
            emitter.complete();
        });

        emitter.onError(e -> {
            log.error(">>>> SSE 连接异常 (客户端可能已断线), id: {}", id, e);
            emitter.completeWithError(e);
        });

        // 保存具体连接
        SESSION_MAP.put(id, emitter);

        // 如果提供了 userId，则建立关联关系
        if (userId != null) {
            SESSION_USER_MAP.put(id, userId);
            // 使用 compute 确保创建 Set 和加入元素的原子性
            USER_SESSION_MAP.compute(userId, (k, set) -> {
                if (set == null) {
                    set = ConcurrentHashMap.newKeySet();
                }
                set.add(id);
                return set;
            });
        }

        log.info(">>>> SSE 连接已建立, id: {}, 关联用户: {}, 当前总连接数: {}", id, userId, SESSION_MAP.size());

        try {
            emitter.send(SseEmitter.event().name("connected").data("连接成功"));
        } catch (IOException e) {
            log.error(">>>> SSE 初始化消息发送失败, id: {}", id, e);
            emitter.completeWithError(e);
            remove(id, emitter);
        }

        return emitter;
    }

    /**
     * 兼容老方法：手动添加连接
     */
    public void add(Long userId, String id, SseEmitter emitter) {
        completeExistingIfPresent(id);
        SESSION_MAP.put(id, emitter);
        if (userId != null) {
            String uId = String.valueOf(userId);
            SESSION_USER_MAP.put(id, uId);
            USER_SESSION_MAP.compute(uId, (k, set) -> {
                if (set == null) {
                    set = ConcurrentHashMap.newKeySet();
                }
                set.add(id);
                return set;
            });
        }
        log.info(">>>> SSE 连接已添加, id: {}, 关联用户: {}, 当前总连接数: {}", id, userId, SESSION_MAP.size());
    }

    /**
     * 移除连接及其关联关系
     */
    public void remove(String id) {
        remove(id, null);
    }

    /**
     * 按 id 移除连接；若传入 expected，仅当会话中仍是该 emitter 时才移除（避免旧连接回调误删新连接）。
     */
    public void remove(String id, SseEmitter expected) {
        SseEmitter current = SESSION_MAP.get(id);
        if (current == null) {
            return;
        }
        if (expected != null && current != expected) {
            return;
        }
        SESSION_MAP.remove(id);

        String userId = SESSION_USER_MAP.remove(id);
        if (userId != null) {
            USER_SESSION_MAP.computeIfPresent(userId, (k, set) -> {
                set.remove(id);
                return set.isEmpty() ? null : set;
            });
        }
        log.info(">>>> SSE 连接已移除, id: {}, 当前总连接数: {}", id, SESSION_MAP.size());
    }

    /**
     * 同 id 建连前：先 complete 旧 emitter，避免重复连接占用与消息错投。
     */
    private void completeExistingIfPresent(String id) {
        SseEmitter existing = SESSION_MAP.get(id);
        if (existing == null) {
            return;
        }
        log.info(">>>> SSE 同 id 重连，先关闭旧连接, id: {}", id);
        disconnectEmitter(id, existing);
    }

    private void disconnectEmitter(String id, SseEmitter emitter) {
        remove(id, emitter);
        try {
            emitter.send(SseEmitter.event().name("close").data("服务端主动关闭连接"));
        } catch (IOException e) {
            log.warn(">>>> SSE 发送关闭信号失败（客户端可能已离线）, id: {}", id);
        }
        emitter.complete();
    }

    /**
     * 按 sseId（{@code userId|clientId}）解析 userId，向该用户在本节点的全部 SSE 连接推送。
     * 业务通知统一走此入口，避免只命中发起请求的那一个 clientId 连接。
     */
    public void sendMessageBySseSessionId(String sseId, String eventName, Object message) {
        Long userId = SseSessionIds.parseUserId(sseId);
        if (userId == null) {
            log.warn(">>>> SSE 推送跳过：无法从 sseId 解析 userId, sseId={}, event={}", sseId, eventName);
            return;
        }
        sendMessageByUserId(userId, eventName, message);
    }

    /**
     * 业务通知推送：优先 {@code userId}（DB owner），否则从 {@code sseId} 解析。
     */
    public void sendNotifyMessage(Long userId, String sseId, String eventName, Object message) {
        if (userId != null) {
            sendMessageByUserId(userId, eventName, message);
            return;
        }
        sendMessageBySseSessionId(sseId, eventName, message);
    }

    /**
     * 根据用户ID批量发送消息
     */
    public void sendMessageByUserId(Long userId, String eventName, Object message) {
        Set<String> connectionIds = USER_SESSION_MAP.get(String.valueOf(userId));
        if (connectionIds == null || connectionIds.isEmpty()) {
            log.info(">>>> 未找到用户 {} 的任何活跃连接，群发消息跳过。事件名：{}", userId, eventName);
            return;
        }
        for (String id : connectionIds) {
            sendMessage(id, eventName, message);
        }
    }

    /**
     * 根据用户ID批量发送消息 (无事件名默认推送)
     */
    public void sendMessageByUserId(Long userId, Object message) {
        Set<String> connectionIds = USER_SESSION_MAP.get(String.valueOf(userId));
        if (connectionIds == null || connectionIds.isEmpty()) {
            log.info(">>>> 未找到用户 {} 的任何活跃连接，群发消息跳过。", userId);
            return;
        }
        for (String id : connectionIds) {
            sendMessage(id, message);
        }
    }

    /**
     * 向指定 id 推送消息 (指定事件名)
     */
    public void sendMessage(String id, String eventName, Object message) {
        SseEmitter emitter = SESSION_MAP.get(id);
        if (emitter != null) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(message));
            } catch (IOException e) {
                log.error(">>>> SSE 推送消息失败, 客户端已离线, id: {}", id);
                emitter.completeWithError(e);
                remove(id, emitter);
            }
        } else {
            log.info(">>>> SSE连接对象不存在或已被回收，消息发送失败，id：{} 事件名：{}", id, eventName);
        }
    }

    /**
     * 向指定 id 推送消息 (无事件名默认推送)
     */
    public void sendMessage(String id, Object message) {
        SseEmitter emitter = SESSION_MAP.get(id);
        if (emitter == null) {
            log.info(">>>> SSE连接对象不存在或已被回收，消息发送失败，id：{} 消息内容：{}", id, message);
            return;
        }
        try {
            emitter.send(SseEmitter.event().data(message));
        } catch (IOException e) {
            log.error(">>>> SSE 推送消息失败, 客户端已离线, id: {}", id);
            emitter.completeWithError(e);
            remove(id, emitter);
        }
    }

    /**
     * 向指定 id 推送消息 (错误消息)
     */
    public void sendFailMessage(String id, Object message) {
        SseEmitter emitter = SESSION_MAP.get(id);
        if (emitter == null) {
            log.info(">>>> SSE连接对象不存在或已被回收，消息发送失败，id：{} 消息内容：{}", id, message);
            return;
        }
        try {
            emitter.send(SseEmitter.event().name("sse_error").data(message));
        } catch (IOException e) {
            log.error(">>>> SSE 推送消息失败, 客户端已离线, id: {}", id);
            emitter.completeWithError(e);
            remove(id, emitter);
        }
    }

    /**
     * 主动关闭指定连接（关键修改点：下发约定好的 close 信号）
     */
    public void complete(String id) {
        SseEmitter emitter = SESSION_MAP.get(id);
        if (emitter != null) {
            disconnectEmitter(id, emitter);
        }
    }

    /**
     * 定时任务：心跳机制保活 (针对具体的每个连接 id 发送)
     */
    @Scheduled(fixedRate = 20000)
    public void sendHeartbeat() {
        if (SESSION_MAP.isEmpty()) {
            return;
        }
        SESSION_MAP.forEach((id, emitter) -> {
            try {
                emitter.send(SseEmitter.event().name("ping").data("heartbeat"));
            } catch (Exception e) {
                log.debug(">>>> SSE 心跳发送失败，客户端已失效，移除连接, id: {}", id);
                emitter.completeWithError(e);
                remove(id, emitter);
            }
        });
    }
}