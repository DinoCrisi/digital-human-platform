package com.lingying.digitalhuman.integration.digitalhuman.dto;

import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Data;

/**
 * 第三方集成统一响应信封（厂商无关）。
 *
 * @param <T> 业务载荷类型
 */
@Data
public class IntegrationResult<T> {

    /** 厂商业务码，0 表示成功 */
    private int code;

    /** 厂商错误或提示文案 */
    private String message;

    /** 成功时的业务数据 */
    private T data;

    /**
     * 是否调用成功。
     *
     * @return {@code true} 当且仅当 {@link #code} 为 0
     */
    public boolean isSuccess() {
        return code == 0;
    }

    /**
     * 获取数据，失败时抛出 {@link BusinessException}。
     *
     * @param failurePrefix 失败时异常消息前缀，可为 null
     * @return 非空 data
     */
    public T requireData(String failurePrefix) {
        if (!isSuccess() || data == null) {
            String msg = failurePrefix != null ? failurePrefix : "第三方接口调用失败";
            if (message != null && !message.isBlank()) {
                msg = msg + ": " + message;
            }
            throw BusinessException.error(msg);
        }
        return data;
    }
}
