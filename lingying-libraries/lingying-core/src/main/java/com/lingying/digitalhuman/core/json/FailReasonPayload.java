package com.lingying.digitalhuman.core.json;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 失败原因结构化载体（序列化为 JSON 字符串落库/透传）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FailReasonPayload {
    /**
     * 面向用户可读的失败原因。
     */
    private String userReason;

    /**
     * 面向排查的原始失败原因（第三方返回/异常信息等）。
     */
    private String systemFailReason;
}

