package com.lingying.digitalhuman.schedule.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lingying.digitalhuman.core.entity.AssetDhUseCount;
import com.lingying.digitalhuman.core.mq.msg.DhUsageMessage;
import com.lingying.digitalhuman.schedule.mapper.AssetDhUseCountMapper;
import com.lingying.digitalhuman.schedule.service.IAssetDhUseCountService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * <p>
 * 数字人使用次数统计 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
@Slf4j
@Service
public class AssetDhUseCountServiceImpl extends ServiceImpl<AssetDhUseCountMapper, AssetDhUseCount> implements IAssetDhUseCountService {

    // 线程安全的本地内存缓冲队列，积攒接收到的 MQ 消息
    private final LinkedBlockingQueue<DhUsageMessage> messageQueue = new LinkedBlockingQueue<>(10000);

    @Override
    public void aggregateInQueue(DhUsageMessage msg) {
        messageQueue.offer(msg);
    }

    /**
     * 定时任务：每 5 秒钟批量将队列中的数据合并，然后落入数据库
     * (请确保启动类或配置类上加了 @EnableScheduling 注解)
     */
    @Scheduled(fixedDelay = 5000)
    public void flushUsageToDb() {
        if (messageQueue.isEmpty()) {
            return;
        }

        // 1. 安全地将队列里的数据全部“倾倒”出来，清空原队列
        List<DhUsageMessage> msgs = new ArrayList<>();
        messageQueue.drainTo(msgs);

        if (msgs.isEmpty()) {
            return;
        }

        // 2. 在内存中按 "userId:digitalHumanId" 维度进行分组聚合
        Map<String, AssetDhUseCount> aggMap = new HashMap<>();
        for (DhUsageMessage msg : msgs) {
            String key = msg.getUserId() + ":" + msg.getDigitalHumanId();

            AssetDhUseCount count = aggMap.computeIfAbsent(key, k -> {
                AssetDhUseCount c = new AssetDhUseCount();

                // 由于原生的批量 INSERT 不走 MyBatis-Plus 自动拦截器，这里需手动塞入雪花 ID
                c.setId(IdWorker.getId());

                c.setUserId(msg.getUserId());
                c.setDigitalHumanId(msg.getDigitalHumanId());
                c.setUseCount(0L); // 初始值
                c.setLastUseTime(msg.getTimestamp());
                return c;
            });

            // 累加使用次数
            count.setUseCount(count.getUseCount() + 1);

            // 时间戳取聚合批次中最新的
            if (msg.getTimestamp().isAfter(count.getLastUseTime())) {
                count.setLastUseTime(msg.getTimestamp());
            }
        }

        try {
            // 3. 批量执行 SQL (Upsert: 存在则更新，不存在则插入)
            List<AssetDhUseCount> toUpdate = new ArrayList<>(aggMap.values());
            this.baseMapper.batchUpsertUseCount(toUpdate);
            log.info(">>>> 批量同步数字人使用统计至 DB 成功，聚合前消息数: {}, 聚合后更新行数: {}", msgs.size(), toUpdate.size());
        } catch (Exception e) {
            log.error(">>>> 批量同步数字人使用统计至 DB 失败", e);
        }
    }
}
