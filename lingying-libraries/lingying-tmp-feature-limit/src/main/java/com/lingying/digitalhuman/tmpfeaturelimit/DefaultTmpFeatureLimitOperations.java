package com.lingying.digitalhuman.tmpfeaturelimit;

import com.lingying.digitalhuman.tmpfeaturelimit.mapper.TmpUserFeatureLimitMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

@RequiredArgsConstructor
@Slf4j
public class DefaultTmpFeatureLimitOperations implements TmpFeatureLimitOperations {

    private final TmpFeatureLimitProperties properties;
    private final TmpUserFeatureLimitMapper mapper;

    @Override
    public void ensureRecord(Long userId, String featureCode) {
        if (userId == null || !StringUtils.hasText(featureCode)) {
            return;
        }
        mapper.insertIfNotExists(userId, featureCode, properties.getDefaultMaxLimit());
    }

    @Override
    public boolean hasRemaining(Long userId, String featureCode) {
        if (userId == null || !StringUtils.hasText(featureCode)) {
            return false;
        }
        return mapper.hasRemaining(userId, featureCode);
    }

    @Override
    public boolean tryConsumeOnce(Long userId, String featureCode) {
        if (userId == null || !StringUtils.hasText(featureCode)) {
            return false;
        }
        return mapper.tryConsumeOnce(userId, featureCode) > 0;
    }

    @Override
    public void refundOne(Long userId, String featureCode) {
        if (userId == null || !StringUtils.hasText(featureCode)) {
            return;
        }
        int rows = mapper.refundOne(userId, featureCode);
        if (rows == 0) {
            log.warn(">>>> TmpFeatureLimit refundOne skipped: userId={}, featureCode={}", userId, featureCode);
        }
    }
}
