package com.lingying.digitalhuman.tmpfeaturelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface TmpFeatureLimit {

    /**
     * 功能 code（存库 feature_code）。
     */
    String featureCode();

    /**
     * CONSUME_ON_SUCCESS：方法成功返回后扣次；CHECK_ONLY：仅校验，由 TaskQueueService 预扣。
     */
    ConsumeMode consumeMode() default ConsumeMode.CONSUME_ON_SUCCESS;
}

