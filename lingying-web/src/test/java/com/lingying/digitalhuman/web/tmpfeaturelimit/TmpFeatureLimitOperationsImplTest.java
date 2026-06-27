package com.lingying.digitalhuman.web.tmpfeaturelimit;

import com.lingying.digitalhuman.tmpfeaturelimit.DefaultTmpFeatureLimitOperations;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitOperations;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitProperties;
import com.lingying.digitalhuman.tmpfeaturelimit.mapper.TmpUserFeatureLimitMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TmpFeatureLimitOperationsImplTest {

    @Mock
    private TmpUserFeatureLimitMapper mapper;

    private final TmpFeatureLimitProperties properties = new TmpFeatureLimitProperties();

    @Test
    void ensureRecord_shouldCallInsertIfNotExists() {
        properties.setEnabled(true);
        properties.setDefaultMaxLimit(5);

        TmpFeatureLimitOperations ops = new DefaultTmpFeatureLimitOperations(properties, mapper);

        ops.ensureRecord(100L, "GEN_VIDEO_FAST");

        verify(mapper, times(1)).insertIfNotExists(
                eq(100L),
                eq("GEN_VIDEO_FAST"),
                eq(5)
        );
    }

    @Test
    void ensureRecord_shouldSkipWhenFeatureCodeBlank() {
        properties.setEnabled(true);
        properties.setDefaultMaxLimit(5);

        TmpFeatureLimitOperations ops = new DefaultTmpFeatureLimitOperations(properties, mapper);

        ops.ensureRecord(100L, "");

        verifyNoInteractions(mapper);
    }

    @Test
    void hasRemaining_shouldDelegateToMapper() {
        when(mapper.hasRemaining(eq(1L), eq("TEXT_GEN_DH"))).thenReturn(true);

        TmpFeatureLimitOperations ops = new DefaultTmpFeatureLimitOperations(properties, mapper);
        assertTrue(ops.hasRemaining(1L, "TEXT_GEN_DH"));
    }

    @Test
    void hasRemaining_shouldReturnFalseWhenUserIdNull() {
        TmpFeatureLimitOperations ops = new DefaultTmpFeatureLimitOperations(properties, mapper);
        assertFalse(ops.hasRemaining(null, "TEXT_GEN_DH"));
        verifyNoInteractions(mapper);
    }

    @Test
    void tryConsumeOnce_shouldReturnTrueWhenUpdated() {
        properties.setEnabled(true);
        properties.setDefaultMaxLimit(5);

        when(mapper.tryConsumeOnce(100L, "COPYWRITING")).thenReturn(1);

        TmpFeatureLimitOperations ops = new DefaultTmpFeatureLimitOperations(properties, mapper);

        boolean ok = ops.tryConsumeOnce(100L, "COPYWRITING");

        verify(mapper, times(1)).tryConsumeOnce(100L, "COPYWRITING");
        assert ok;
    }

    @Test
    void tryConsumeOnce_shouldReturnFalseWhenNoRowUpdated() {
        properties.setEnabled(true);
        properties.setDefaultMaxLimit(5);

        when(mapper.tryConsumeOnce(100L, "COPYWRITING")).thenReturn(0);

        TmpFeatureLimitOperations ops = new DefaultTmpFeatureLimitOperations(properties, mapper);

        boolean ok = ops.tryConsumeOnce(100L, "COPYWRITING");

        verify(mapper, times(1)).tryConsumeOnce(100L, "COPYWRITING");
        assert !ok;
    }
}
