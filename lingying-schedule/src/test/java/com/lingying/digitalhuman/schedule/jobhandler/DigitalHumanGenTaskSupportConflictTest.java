package com.lingying.digitalhuman.schedule.jobhandler;

import com.lingying.digitalhuman.schedule.consumer.digitalhuman.DigitalHumanGenTaskSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DigitalHumanGenTaskSupportConflictTest {

    @Test
    void isLikelyConcurrentConflict_shouldMatchKnownConflictMessages() {
        assertTrue(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict("更新训练视频地址失败"));
        assertTrue(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict("数字人训练成功但数据库状态更新失败"));
        assertTrue(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict("数字人已标记失败，无法更新训练视频地址"));
    }

    @Test
    void isLikelyConcurrentConflict_shouldIgnoreGeneralErrors() {
        assertFalse(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict("第三方任务失败"));
        assertFalse(DigitalHumanGenTaskSupport.isLikelyConcurrentConflict(null));
    }
}
