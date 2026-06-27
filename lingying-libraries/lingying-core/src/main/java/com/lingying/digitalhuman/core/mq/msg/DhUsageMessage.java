package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 数字人使用统计 MQ 消息体
 */
@Data
public class DhUsageMessage {
    /**
     * 用户ID
     **/
    private Long userId;
    /**
     * 数字人ID
     **/
    private Long digitalHumanId;
    /**
     * 使用时间
     **/
    private LocalDateTime timestamp;
}