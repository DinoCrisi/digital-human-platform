package com.lingying.digitalhuman.schedule.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.AssetDhUseCount;
import com.lingying.digitalhuman.core.mq.msg.DhUsageMessage;

/**
 * <p>
 * 数字人使用次数统计 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
public interface IAssetDhUseCountService extends IService<AssetDhUseCount> {

    /**
     * 将从 MQ 接收到的消息放入本地缓冲队列中
     * 消费者调用此方法，绝不阻塞
     */
    void aggregateInQueue(DhUsageMessage msg);

}
