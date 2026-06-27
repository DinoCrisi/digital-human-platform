package com.lingying.digitalhuman.idempotent;

import org.intellij.lang.annotations.Language;

import java.lang.annotation.*;
import java.util.concurrent.TimeUnit;

/**
 * 接口幂等性注解
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {
    /**
     * SpEL 表达式，用于提取请求参数生成唯一 Key
     * 例如: "#userId + '-' + #request.prompt"
     */
    @Language("SpEL")
    String key();

    /**
     * 锁定时间 (覆盖全局配置)。默认 -1 表示使用全局配置。
     */
    long expireTime() default -1;

    /**
     * 时间单位
     */
    TimeUnit timeUnit() default TimeUnit.MILLISECONDS;

    /**
     * 触发幂等拦截时的提示信息。默认空字符串表示使用全局配置。
     */
    String message() default "";
}