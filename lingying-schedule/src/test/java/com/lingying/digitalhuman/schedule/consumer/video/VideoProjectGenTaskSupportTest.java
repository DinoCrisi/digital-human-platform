package com.lingying.digitalhuman.schedule.consumer.video;

import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.core.entity.VideoProject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoProjectGenTaskSupportTest {

    private final VideoProjectGenTaskSupport support = new VideoProjectGenTaskSupport();

    @Test
    void shouldSkipWhenProjectMissing() {
        assertTrue(support.shouldSkipSubmitAndAck(null, 1L));
    }

    @Test
    void shouldSkipWhenAlreadySuccess() {
        VideoProject project = new VideoProject();
        project.setStatus(VideoProjectStatus.SUCCESS.getCode());
        assertTrue(support.shouldSkipSubmitAndAck(project, 1L));
    }

    @Test
    void shouldSkipWhenThirdpartyTaskIdPresent() {
        VideoProject project = new VideoProject();
        project.setStatus(VideoProjectStatus.QUEUED.getCode());
        project.setThirdpartyTaskId("task-123");
        assertTrue(support.shouldSkipSubmitAndAck(project, 1L));
    }

    @Test
    void shouldNotSkipWhenQueuedWithoutTaskId() {
        VideoProject project = new VideoProject();
        project.setStatus(VideoProjectStatus.QUEUED.getCode());
        assertFalse(support.shouldSkipSubmitAndAck(project, 1L));
    }
}
