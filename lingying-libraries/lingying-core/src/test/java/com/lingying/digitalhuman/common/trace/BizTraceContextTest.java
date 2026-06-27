package com.lingying.digitalhuman.common.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BizTraceContextTest {

    @AfterEach
    void tearDown() {
        BizTraceContext.clear();
    }

    @Test
    void setFastVideoV2_putsAllMdcKeys() {
        BizTraceContext.set(BizRootType.FAST_VIDEO_V2, 100L, BizStep.TRAINING, 200L);
        assertEquals("FAST_VIDEO_V2", MDC.get(BizTraceContext.MDC_ROOT_TYPE));
        assertEquals("100", MDC.get(BizTraceContext.MDC_ROOT_ID));
        assertEquals("TRAINING", MDC.get(BizTraceContext.MDC_STEP));
        assertEquals("200", MDC.get(BizTraceContext.MDC_ENTITY_ID));
    }

    @Test
    void setTrainingOnly_hasEntityWithoutRootId() {
        BizTraceContext.setTrainingOnly(42L);
        assertEquals("TRAINING_VIDEO", MDC.get(BizTraceContext.MDC_ROOT_TYPE));
        assertEquals("42", MDC.get(BizTraceContext.MDC_ENTITY_ID));
        assertNull(MDC.get(BizTraceContext.MDC_ROOT_ID));
    }

    @Test
    void clear_removesAllKeys() {
        BizTraceContext.set(BizRootType.VIDEO_PROJECT, 1L, BizStep.DUIX_GEN, null);
        BizTraceContext.clear();
        assertNull(MDC.get(BizTraceContext.MDC_ROOT_ID));
        assertNull(MDC.get(BizTraceContext.MDC_STEP));
    }

    @Test
    void setDigitalHuman_putsRootAndStep() {
        BizTraceContext.setDigitalHuman(77L, BizStep.DH_PIPELINE);
        assertEquals("DIGITAL_HUMAN", MDC.get(BizTraceContext.MDC_ROOT_TYPE));
        assertEquals("77", MDC.get(BizTraceContext.MDC_ROOT_ID));
        assertEquals("DH_PIPELINE", MDC.get(BizTraceContext.MDC_STEP));
    }

    @Test
    void wrap_propagatesMdcToChildThread() throws Exception {
        BizTraceContext.set(BizRootType.FAST_VIDEO_V2, 9L, BizStep.DUIX_GEN, 8L);
        AtomicReference<String> childRoot = new AtomicReference<>();
        Thread t = new Thread(BizTraceContext.wrap(() -> childRoot.set(MDC.get(BizTraceContext.MDC_ROOT_ID))));
        t.start();
        t.join();
        assertEquals("9", childRoot.get());
        assertEquals("9", MDC.get(BizTraceContext.MDC_ROOT_ID));
    }
}
