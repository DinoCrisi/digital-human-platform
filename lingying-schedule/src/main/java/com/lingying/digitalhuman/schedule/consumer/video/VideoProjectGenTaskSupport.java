package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.core.entity.VideoProject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 视频作品（常规 / 快速 / 销售创作口播提交）与补偿任务共用：分布式锁 key、幂等跳过。
 * <p>
 * 锁 {@link LockKeyConstants#VIDEO_PROJECT_COMPENSATE} 与 {@link com.lingying.digitalhuman.schedule.jobhandler.VideoProjectStuckCompensationJob}
 * 一致，避免 MQ 消费与补偿 job 并发重复提交第三方。
 */
@Slf4j
@Component
public class VideoProjectGenTaskSupport {

    public static final int LOCK_LEASE_MINUTES = 30;

    public String lockKey(Long projectId) {
        return LockKeyConstants.VIDEO_PROJECT_COMPENSATE.formatted(projectId);
    }

    /**
     * @return true 表示应直接 ACK、不再提交第三方（不存在 / 已终态 / 已存在 thirdpartyTaskId）
     */
    public boolean shouldSkipSubmitAndAck(VideoProject project, Long projectId) {
        if (project == null) {
            log.warn(">>>> 视频作品 {} 不存在，跳过并 ACK", projectId);
            return true;
        }
        Integer statusCode = project.getStatus();
        if (statusCode != null) {
            if (statusCode == VideoProjectStatus.SUCCESS.getCode()) {
                log.warn(">>>> 视频作品 {} 已成功，跳过并 ACK", projectId);
                return true;
            }
            if (statusCode == VideoProjectStatus.FAILURE.getCode()) {
                log.warn(">>>> 视频作品 {} 已失败，跳过并 ACK", projectId);
                return true;
            }
        }
        if (StrUtil.isNotBlank(project.getThirdpartyTaskId())) {
            log.info(">>>> 视频作品 {} 已提交第三方 taskId={}，跳过重复提交并 ACK",
                    projectId, StrUtil.sub(project.getThirdpartyTaskId(), 0, 32));
            return true;
        }
        return false;
    }
}
