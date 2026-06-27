package com.lingying.digitalhuman.schedule.jobhandler;

import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class TestJobHandler {

    /**
     * 1. 简单任务示例
     */
    @XxlJob("demoJobHandler")
    public void demoJobHandler() throws Exception {
        // 使用 XxlJobHelper 打印日志，这些日志会同步到 XXL-JOB 调度中心
        XxlJobHelper.log("XXL-JOB, Hello World.");

        log.info("测试任务开始执行...");

        for (int i = 0; i < 5; i++) {
            XxlJobHelper.log("beat at:" + i);
            log.info("正在处理数据序列: {}", i);
            TimeUnit.SECONDS.sleep(1);
        }

        // 显式设置任务执行结果（可选，默认为成功）
        XxlJobHelper.handleSuccess();
    }
}