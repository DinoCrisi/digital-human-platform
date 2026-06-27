package com.lingying.digitalhuman.core.message;

import lombok.Data;

/**
 * SSE连接消息
 *
 * @since: 2026/5/6
 */
@Data
public class GlobalSseMessage<T> {
    /**
     * 任务ID，用于精确匹配具体任务
     */
    private String taskId;
    /**
     * 任务是否成功
     */
    private Boolean isSuccess;
    /**
     * 真正的业务数据
     */
    private T data;

    /**
     * 静态工厂方法
     *
     * @param <T> 声明方法泛型
     */
    public static <T> GlobalSseMessage<T> success(String taskId, T data) {
        GlobalSseMessage<T> message = new GlobalSseMessage<>();
        message.setTaskId(taskId);
        message.setData(data);
        message.setIsSuccess(true);
        return message;
    }

    /**
     * 静态工厂方法
     *
     * @param <T> 声明方法泛型
     */
    public static <T> GlobalSseMessage<T> fail(String taskId, T data) {
        GlobalSseMessage<T> message = new GlobalSseMessage<>();
        message.setTaskId(taskId);
        message.setData(data);
        message.setIsSuccess(false);
        return message;
    }
}