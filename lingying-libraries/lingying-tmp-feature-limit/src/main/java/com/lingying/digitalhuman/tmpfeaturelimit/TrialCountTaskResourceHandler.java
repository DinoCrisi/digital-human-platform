package com.lingying.digitalhuman.tmpfeaturelimit;

import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.taskqueue.TaskResourceHandler;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class TrialCountTaskResourceHandler implements TaskResourceHandler {

    public static final String RESOURCE_TYPE = "TRIAL_COUNT";

    private final TmpFeatureLimitOperations operations;

    @Override
    public void preDeduct(Long userId, String featureCode, int amount) {
        if (amount != 1) {
            throw BusinessException.error("试用次数每次仅支持扣减 1 次");
        }
        operations.ensureRecord(userId, featureCode);
        if (!operations.tryConsumeOnce(userId, featureCode)) {
            throw BusinessException.build(ResultCodeEnum.FEATURE_LIMIT_EXCEEDED);
        }
    }

    @Override
    public void confirmDeduct(Long userId, String featureCode, int reservedAmount, int actualAmount) {
        // 试用次数 preDeduct 已占坑，成功 no-op
    }

    @Override
    public void refund(Long userId, String featureCode, int amount) {
        if (amount != 1) {
            return;
        }
        operations.refundOne(userId, featureCode);
    }

    @Override
    public String resourceType() {
        return RESOURCE_TYPE;
    }
}
