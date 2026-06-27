package com.lingying.digitalhuman.schedule;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.integration.duix.DuixAvatarSdk;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;

@SpringBootTest
public class lingyingScheduleApplicationTest {

    @Resource
    DuixAvatarSdk duixAvatarSdk;

    @Test
    public void test() throws Exception {

        DuixAvatarSdk.TrainModelRequest request = new DuixAvatarSdk.TrainModelRequest();
        request.setVideoUrl("https://lingying-shuziren.oss-cn-shanghai.aliyuncs.com/2026-05-0716-22-09/cc8c96d3be78db73870ab7c231d3affb.mp4");

        DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TrainModelData> response = duixAvatarSdk.trainModel(request);
        System.out.printf(JSON.toJSONString(response));
    }
}
