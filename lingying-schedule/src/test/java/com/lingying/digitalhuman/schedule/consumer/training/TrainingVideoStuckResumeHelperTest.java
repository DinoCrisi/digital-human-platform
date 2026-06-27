package com.lingying.digitalhuman.schedule.consumer.training;

import com.lingying.digitalhuman.common.enums.TrainingVideoEnum;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingVideoStuckResumeHelperTest {

    @Test
    void isEligibleForCompensate_requiresStatusZeroAndVideoUrl() {
        AssetTrainingVideo ok = new AssetTrainingVideo();
        ok.setTrainingStatus(0);
        ok.setVideoUrl("https://example.com/a.mp4");
        assertTrue(TrainingVideoStuckResumeHelper.isEligibleForCompensate(ok));

        AssetTrainingVideo noUrl = new AssetTrainingVideo();
        noUrl.setTrainingStatus(0);
        assertFalse(TrainingVideoStuckResumeHelper.isEligibleForCompensate(noUrl));

        AssetTrainingVideo trained = new AssetTrainingVideo();
        trained.setTrainingStatus(1);
        trained.setVideoUrl("https://example.com/a.mp4");
        assertFalse(TrainingVideoStuckResumeHelper.isEligibleForCompensate(trained));

        AssetTrainingVideo authFailed = new AssetTrainingVideo();
        authFailed.setTrainingStatus(0);
        authFailed.setStatus(TrainingVideoEnum.AUTH_FAILED.code);
        authFailed.setVideoUrl("https://example.com/a.mp4");
        assertFalse(TrainingVideoStuckResumeHelper.isEligibleForCompensate(authFailed));
    }

    @Test
    void isEligibleForCompensate_authorizingWithVideoUrl_isEligible() {
        AssetTrainingVideo authorizing = new AssetTrainingVideo();
        authorizing.setTrainingStatus(0);
        authorizing.setStatus(TrainingVideoEnum.AUTHORIZING.code);
        authorizing.setVideoUrl("https://example.com/a.mp4");
        assertTrue(TrainingVideoStuckResumeHelper.isEligibleForCompensate(authorizing));
    }

    @Test
    void shouldStopAutoCompensate_respectsMaxAttempts() {
        assertFalse(TrainingVideoStuckResumeHelper.shouldStopAutoCompensate(1, 3));
        assertFalse(TrainingVideoStuckResumeHelper.shouldStopAutoCompensate(3, 3));
        assertTrue(TrainingVideoStuckResumeHelper.shouldStopAutoCompensate(4, 3));
    }
}
