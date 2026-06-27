package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 服务重启后恢复视频作品 Duix 生视频等待标记。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoProjectDuixWaitRecovery {

    private final IVideoProjectService videoProjectService;
    private final VideoProjectDuixWaitTracker duixWaitTracker;

    @EventListener(ApplicationReadyEvent.class)
    public void recoverDuixWaitMarkers() {
        List<VideoProject> candidates = videoProjectService.list(new LambdaQueryWrapper<VideoProject>()
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .isNotNull(VideoProject::getThirdpartyTaskId)
                .ne(VideoProject::getThirdpartyTaskId, "")
                .last("LIMIT 100"));
        if (candidates.isEmpty()) {
            return;
        }
        int restored = 0;
        for (VideoProject project : candidates) {
            if (project == null || project.getId() == null) {
                continue;
            }
            if (shouldClearTerminalSalesCreative(project)) {
                duixWaitTracker.clear(project.getId(), "recovery_main_video_ready");
                continue;
            }
            if (duixWaitTracker.isWaiting(project.getId())) {
                continue;
            }
            String taskCode = project.getThirdpartyTaskId();
            if (StrUtil.isBlank(taskCode)) {
                continue;
            }
            duixWaitTracker.markWaiting(project.getId(), taskCode);
            restored++;
        }
        if (restored > 0) {
            log.info(">>>> 视频作品 Duix 等待标记重启恢复完成，恢复数量={}", restored);
        }
    }

    private static boolean shouldClearTerminalSalesCreative(VideoProject project) {
        if (!Objects.equals(project.getCreateType(), com.lingying.digitalhuman.common.constant.VideoProjectCreateType.SALES_CREATIVE)) {
            return false;
        }
        SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(project.getPipelineContext());
        return ctx.isMainVideoReady();
    }
}
