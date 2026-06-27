package com.lingying.digitalhuman.core.support;

import com.lingying.digitalhuman.common.constant.FastVideoTrainingType;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.VideoProject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VideoProjectRetrySupportTest {

    @Test
    void forceFast_shouldRejectDeprecatedV1() {
        VideoProject p = new VideoProject();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_FORCE_FAST));
        assertEquals("快速创作 V1 已废弃，请使用 mode=auto", ex.getMessage());
    }

    @Test
    void forceNormal_shouldResolveNormalTopic() {
        VideoProject p = new VideoProject();
        assertEquals(MqTopicConstants.VIDEO_GENERATION_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_FORCE_NORMAL));
    }

    @Test
    void forceNormal_shouldRejectFastProject() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.FAST);
        assertThrows(BusinessException.class,
                () -> VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_FORCE_NORMAL));
    }

    @Test
    void forceV2_shouldResolvePendingRegisterWhenNewUploadTrainingUnready() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.FAST);
        p.setFastTrainingSource(FastVideoTrainingType.NEW_UPLOAD);
        p.setTrainingVideoId(123L);
        p.setThirdpartyDhId("");
        assertEquals(MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_FORCE_V2));
    }

    @Test
    void forceV2_shouldRejectNormalProject() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.NORMAL);
        assertThrows(BusinessException.class,
                () -> VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_FORCE_V2));
    }

    @Test
    void auto_normalCreateType_shouldAlwaysUseNormalTopic() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.NORMAL);
        p.setTrainingVideoId(999L);
        p.setThirdpartyDhId(null);
        assertEquals(VideoProjectRetrySupport.RetryScenario.NORMAL, VideoProjectRetrySupport.resolveScenario(p));
        assertEquals(MqTopicConstants.VIDEO_GENERATION_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }

    @Test
    void auto_fastNewUploadPending_shouldUsePendingRegister() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.FAST);
        p.setFastTrainingSource(FastVideoTrainingType.NEW_UPLOAD);
        p.setTrainingVideoId(123L);
        p.setThirdpartyDhId(null);
        assertEquals(VideoProjectRetrySupport.RetryScenario.FAST_V2_NEW_UPLOAD_PENDING,
                VideoProjectRetrySupport.resolveScenario(p));
        assertEquals(MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }

    @Test
    void auto_fastNewUploadReady_shouldUseNormalTopic() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.FAST);
        p.setFastTrainingSource(FastVideoTrainingType.NEW_UPLOAD);
        p.setTrainingVideoId(123L);
        p.setThirdpartyDhId("dh-1");
        p.setVoiceId(9L);
        p.setResultAudioUrl("https://audio");
        assertEquals(VideoProjectRetrySupport.RetryScenario.FAST_V2_NEW_UPLOAD_READY,
                VideoProjectRetrySupport.resolveScenario(p));
        assertEquals(MqTopicConstants.VIDEO_GENERATION_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }

    @Test
    void auto_fastExisting_shouldUseNormalTopic() {
        VideoProject p = new VideoProject();
        p.setCreateType(VideoProjectCreateType.FAST);
        p.setFastTrainingSource(FastVideoTrainingType.EXISTING);
        p.setTrainingVideoId(123L);
        p.setThirdpartyDhId("dh-1");
        p.setVoiceId(9L);
        p.setResultAudioUrl("https://audio");
        assertEquals(VideoProjectRetrySupport.RetryScenario.FAST_V2_EXISTING,
                VideoProjectRetrySupport.resolveScenario(p));
        assertEquals(MqTopicConstants.VIDEO_GENERATION_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }

    @Test
    void auto_legacyNullCreateType_shouldPreferPendingRegisterWhenThirdpartyDhMissing() {
        VideoProject p = new VideoProject();
        p.setTrainingVideoId(123L);
        p.setThirdpartyDhId(null);
        assertEquals(MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }

    @Test
    void auto_legacyNullCreateType_shouldPreferNormalWhenThirdpartyDhPresent() {
        VideoProject p = new VideoProject();
        p.setTrainingVideoId(123L);
        p.setThirdpartyDhId("dh-1");
        assertEquals(VideoProjectRetrySupport.RetryScenario.LEGACY_FAST_INFERRED,
                VideoProjectRetrySupport.resolveScenario(p));
        assertEquals(MqTopicConstants.VIDEO_GENERATION_TASK,
                VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }

    @Test
    void auto_legacyUnrecoverable_shouldThrow() {
        VideoProject p = new VideoProject();
        assertThrows(BusinessException.class,
                () -> VideoProjectRetrySupport.resolveTopic(p, VideoProjectRetrySupport.MODE_AUTO));
    }
}
