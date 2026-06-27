package com.lingying.digitalhuman.web;

import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.core.mq.MqProducer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * lingyingWebApplication 的集成测试类
 * 用于验证 Spring 上下文是否能成功启动
 */
@SpringBootTest
class LingHuanWebApplicationTests {

    @Resource
    MqProducer mqProducer;

    @Test
    void contextLoads() {
        mqProducer.send(MqTopicConstants.TRAINING_VIDEO_LICENSE_TASK, "测试");

    }
/*
    @Autowired
    private MinioClient minioClient;

    @Autowired
    private MinioProperties minioProperties;

    @Test
    public void testUpload() throws Exception {
        String bucketName = minioProperties.getBucketName();

        // 1. 检查存储桶是否存在，不存在则创建
        boolean found = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build());
        if (!found) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
            System.out.println(">>>> 成功创建存储桶: " + bucketName);
        }

        // 2. 准备一段简单的测试文本作为文件内容
        String content = "Hello MinIO, this is a test file from lingying project.";
        byte[] bytes = content.getBytes();
        ByteArrayInputStream bais = new ByteArrayInputStream(bytes);

        // 3. 执行上传
        minioClient.putObject(
                PutObjectArgs.builder()
                        .bucket(bucketName)
                        .object("test/hello.txt") // 存储路径和文件名
                        .stream(bais, bytes.length, -1)
                        .contentType("text/plain")
                        .build()
        );

        System.out.println(">>>> 文件上传成功！存储路径: " + bucketName + "/test/hello.txt");
    }*/

}