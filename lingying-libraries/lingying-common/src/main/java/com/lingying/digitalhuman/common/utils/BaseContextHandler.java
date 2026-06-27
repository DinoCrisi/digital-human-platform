package com.lingying.digitalhuman.common.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class BaseContextHandler {

    // 存放 Map，实现“一个线程，多个变量”
    private static final ThreadLocal<Map<String, Object>> THREAD_LOCAL = ThreadLocal.withInitial(HashMap::new);

    /**
     * 存入数据
     */
    public static void set(String key, Object value) {
        THREAD_LOCAL.get().put(key, value);
    }

    /**
     * 获取数据（带泛型自动转换）
     */
    @SuppressWarnings("unchecked")
    public static <T> T get(String key) {
        return (T) THREAD_LOCAL.get().get(key);
    }

    /**
     * 获取数据并提供默认值
     */
    @SuppressWarnings("unchecked")
    public static <T> T getOrDefault(String key, T defaultValue) {
        return (T) THREAD_LOCAL.get().getOrDefault(key, defaultValue);
    }

    /**
     * 移除某个指定的 key
     */
    public static void remove(String key) {
        THREAD_LOCAL.get().remove(key);
    }

    /**
     * 彻底清除：拦截器最后一定要调用这个，防止内存泄漏
     */
    public static void clear() {
        THREAD_LOCAL.remove();
    }
}