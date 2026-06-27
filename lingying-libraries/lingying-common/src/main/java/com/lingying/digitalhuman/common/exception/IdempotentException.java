package com.lingying.digitalhuman.common.exception;

/**
 * 幂等性校验失败异常
 */
public class IdempotentException extends RuntimeException {
    public IdempotentException(String message) {
        super(message);
    }
}