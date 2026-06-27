package com.lingying.digitalhuman.schedule.consumer.video;

import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.core.entity.VideoProject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoProjectStuckResumeHelperTest {

    @Test
    void shouldHoldForManualRetry_whenNotNormalVideoGenerationTopic_shouldFalse() {
        VideoProject project = new VideoProject();
        project.setThirdpartyDhId(null);
        project.setResultAudioUrl(null);
        assertFalse(VideoProjectStuckResumeHelper.shouldHoldForManualRetry(
                MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK, project));
    }

    @Test
    void shouldHoldForManualRetry_whenMissingThirdpartyDhId_shouldTrue() {
        VideoProject project = new VideoProject();
        project.setThirdpartyDhId("");
        project.setResultAudioUrl("https://oss.example/audio.mp3");
        assertTrue(VideoProjectStuckResumeHelper.shouldHoldForManualRetry(
                MqTopicConstants.VIDEO_GENERATION_TASK, project));
    }

    @Test
    void shouldHoldForManualRetry_whenMissingResultAudio_shouldTrue() {
        VideoProject project = new VideoProject();
        project.setThirdpartyDhId("dh-model-id");
        project.setResultAudioUrl("");
        assertTrue(VideoProjectStuckResumeHelper.shouldHoldForManualRetry(
                MqTopicConstants.VIDEO_GENERATION_TASK, project));
    }

    @Test
    void shouldHoldForManualRetry_whenPrerequisitesReady_shouldFalse() {
        VideoProject project = new VideoProject();
        project.setThirdpartyDhId("dh-model-id");
        project.setResultAudioUrl("https://oss.example/audio.mp3");
        assertFalse(VideoProjectStuckResumeHelper.shouldHoldForManualRetry(
                MqTopicConstants.VIDEO_GENERATION_TASK, project));
    }

    @Test
    void shouldStopAutoResume_whenAttemptsAtOrBelowLimit_shouldFalse() {
        assertFalse(VideoProjectStuckResumeHelper.shouldStopAutoResume(1, 1));
        assertFalse(VideoProjectStuckResumeHelper.shouldStopAutoResume(2, 2));
        assertFalse(VideoProjectStuckResumeHelper.shouldStopAutoResume(0, 1));
    }

    @Test
    void shouldStopAutoResume_whenAttemptsExceedLimit_shouldTrue() {
        assertTrue(VideoProjectStuckResumeHelper.shouldStopAutoResume(2, 1));
        assertTrue(VideoProjectStuckResumeHelper.shouldStopAutoResume(3, 2));
    }

    @Test
    void shouldStopAutoResume_shouldGuardInvalidMaxAttempts() {
        assertFalse(VideoProjectStuckResumeHelper.shouldStopAutoResume(1, 0));
        assertTrue(VideoProjectStuckResumeHelper.shouldStopAutoResume(2, 0));
    }
}
