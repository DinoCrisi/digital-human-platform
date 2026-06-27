package com.lingying.digitalhuman.web.service.salescreative;

import com.lingying.digitalhuman.core.entity.SalesCreativeSession;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 冷归档定时任务：30 天无访问且无新消息的热会话打包至 OSS。
 */
@Slf4j
@Component
public class SalesCreativeArchiveJob {

    @Value("${sales.creative.archive.idle-days:30}")
    private int idleDays;

    @Value("${sales.creative.archive.enabled:true}")
    private boolean enabled;

    @Resource
    private SalesCreativeArchiveService archiveService;

    @Scheduled(cron = "${sales.creative.archive.cron:0 30 3 * * ?}")
    public void archiveIdleSessions() {
        if (!enabled) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(idleDays);
        List<SalesCreativeSession> sessions = archiveService.findIdleHotSessions(cutoff);
        if (sessions.isEmpty()) {
            return;
        }
        log.info("销售创作台冷归档开始，候选会话数={}", sessions.size());
        for (SalesCreativeSession session : sessions) {
            try {
                archiveService.archiveSession(session);
            } catch (Exception e) {
                log.error("归档会话失败 sessionId={}", session.getId(), e);
            }
        }
    }
}
