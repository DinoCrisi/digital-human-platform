package com.lingying.digitalhuman.tmpfeaturelimit;

public enum ConsumeMode {

    /**
     * Controller 方法成功返回后扣次（同步/SSE 默认）。
     */
    CONSUME_ON_SUCCESS,

    /**
     * 仅校验剩余次数；扣次由 TaskQueueService.preDeductAndRecord 负责。
     */
    CHECK_ONLY
}
