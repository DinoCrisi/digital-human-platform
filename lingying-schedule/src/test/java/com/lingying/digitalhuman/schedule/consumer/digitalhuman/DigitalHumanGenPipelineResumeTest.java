package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.integration.utils.MediaUrlClassifier;
import org.junit.jupiter.api.Test;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DigitalHumanGenPipelineResumeTest {

    private static final Predicate<String> OWN_OSS = url ->
            MediaUrlClassifier.isOwnOssUrl(url, "my-bucket", "oss-cn-hangzhou.aliyuncs.com");

    @Test
    void resolveResumeStage_ownOssTrainingVideo_shouldDuixOnly() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        dh.setTrainingVideoUrl("https://my-bucket.oss-cn-hangzhou.aliyuncs.com/lingying/video.mp4");
        dh.setThirdpartyId(null);
        assertEquals(DigitalHumanGenPipeline.ResumeStage.DUIX_TRAIN_ONLY,
                DigitalHumanGenPipeline.resolveResumeStage(dh, OWN_OSS));
    }

    @Test
    void resolveResumeStage_volcTemporaryTrainingVideo_shouldRegenerateFromScratch() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        dh.setTrainingVideoUrl("https://${API_KEY:please-set-me}/doubao-seedance-2-0/a.mp4?X-Tos-Expires=86400");
        dh.setThirdpartyId(null);
        assertEquals(DigitalHumanGenPipeline.ResumeStage.VOLC_FROM_SCRATCH,
                DigitalHumanGenPipeline.resolveResumeStage(dh, OWN_OSS));
    }

    @Test
    void resolveResumeStage_volcTaskSubmitted_shouldPollThenTrain() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        dh.setThirdpartyVideoTaskCode("volc-task-1");
        dh.setTrainingVideoUrl(null);
        assertEquals(DigitalHumanGenPipeline.ResumeStage.VOLC_POLL_THEN_TRAIN,
                DigitalHumanGenPipeline.resolveResumeStage(dh, OWN_OSS));
    }

    @Test
    void resolveResumeStage_freshStart_shouldVolcFromScratch() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        assertEquals(DigitalHumanGenPipeline.ResumeStage.VOLC_FROM_SCRATCH,
                DigitalHumanGenPipeline.resolveResumeStage(dh, OWN_OSS));
    }

    @Test
    void resolveResumeStage_ownOssWithVolcTask_shouldPreferDuixOnly() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        dh.setTrainingVideoUrl("https://my-bucket.oss-cn-hangzhou.aliyuncs.com/lingying/video.mp4");
        dh.setThirdpartyVideoTaskCode("volc-task-1");
        dh.setThirdpartyId(null);
        assertEquals(DigitalHumanGenPipeline.ResumeStage.DUIX_TRAIN_ONLY,
                DigitalHumanGenPipeline.resolveResumeStage(dh, OWN_OSS));
    }

    @Test
    void isGenerationComplete_shouldTrueWhenSuccessWithThirdpartyId() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        dh.setStatus(1);
        dh.setThirdpartyId("model-123");
        assertTrue(DigitalHumanGenPipeline.isGenerationComplete(dh));
    }

    @Test
    void isGenerationComplete_shouldFalseWhenProcessing() {
        AssetDigitalHuman dh = new AssetDigitalHuman();
        dh.setStatus(0);
        dh.setThirdpartyId(null);
        assertFalse(DigitalHumanGenPipeline.isGenerationComplete(dh));
    }

    @Test
    void isLikelyConcurrentConflict_shouldDetectTrainingVideoPersistFailure() {
        assertTrue(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict("更新训练视频地址失败"));
        assertFalse(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict("人像图片地址为空，无法图生视频"));
    }
}
