package com.lingying.digitalhuman.integration.aliyun;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.aliyun.auth.credentials.Credential;
import com.aliyun.auth.credentials.provider.StaticCredentialProvider;
import com.aliyun.sdk.service.cloudauth20190307.AsyncClient;
import com.aliyun.sdk.service.cloudauth20190307.models.CompareFacesRequest;
import com.aliyuncs.CommonRequest;
import com.aliyuncs.CommonResponse;
import com.aliyuncs.DefaultAcsClient;
import com.aliyuncs.IAcsClient;
import com.aliyuncs.http.MethodType;
import com.aliyuncs.http.ProtocolType;
import com.aliyuncs.profile.DefaultProfile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.*;

/**
 * 阿里云服务封装类 (实人认证比对 & 视频转文本)
 * 采用阿里官方原生异步 SDK (AsyncClient) + CommonRequest 架构
 */
@Slf4j
@Service
public class AliyunAuthService {

    private final AliyunProperties aliyunProperties;

    public AliyunAuthService(AliyunProperties aliyunProperties) {
        this.aliyunProperties = aliyunProperties;
    }

    // 实人认证异步客户端 (V2 架构)
    private AsyncClient cloudAuthClient;

    // 语音识别客户端 (基于 aliyun-java-sdk-core 4.7.8 的 V1 架构)
    private IAcsClient nlsClient;

    // 用于发起普通请求的线程池
    private ExecutorService executor;
    // 用于轮询转写结果的调度线程池
    private ScheduledExecutorService scheduler;

    @PostConstruct
    public void init() {
        String accessKeyId = aliyunProperties.getAccessKeyId();
        String accessKeySecret = aliyunProperties.getAccessKeySecret();

        // 1. 初始化实人认证的 AsyncClient
        StaticCredentialProvider provider = StaticCredentialProvider.create(Credential.builder()
                .accessKeyId(accessKeyId)
                .accessKeySecret(accessKeySecret)
                .build());

        cloudAuthClient = AsyncClient.builder()
                .region("cn-shanghai") // 实人认证通常采用上海节点
                .credentialsProvider(provider)
                .build();

        // 2. 初始化录音文件识别的 IAcsClient
        DefaultProfile profile = DefaultProfile.getProfile("cn-shanghai", accessKeyId, accessKeySecret);
        nlsClient = new DefaultAcsClient(profile);

        // 3. 初始化线程池
        executor = Executors.newFixedThreadPool(10);
        scheduler = Executors.newScheduledThreadPool(4);
    }

    @PreDestroy
    public void destroy() {
        if (cloudAuthClient != null) {
            cloudAuthClient.close();
        }
        if (nlsClient != null) {
            nlsClient.shutdown();
        }
        if (executor != null) {
            executor.shutdown();
        }
        if (scheduler != null) {
            scheduler.shutdown();
        }
    }

    /**
     * 将视频 URL 通过 OSS 截帧功能转为图片 URL
     */
    private String convertVideoToFrameUrl(String videoUrl) {
        if (videoUrl == null || videoUrl.isEmpty()) {
            return videoUrl;
        }
        // x-oss-process=video/snapshot,t_1000,f_jpg 意为：截取视频第 1000ms（1秒）处的画面，保存为 JPG
        // w_800 表示宽度限制缩放至 800，防止图片过大导致比对超时
        String snapshotParam = "x-oss-process=video/snapshot,t_1000,f_jpg,w_800,m_fast";
        return videoUrl.contains("?") ? videoUrl + "&" + snapshotParam : videoUrl + "?" + snapshotParam;
    }

    /**
     * 验证两个视频中的人脸是否为同一个人
     * 利用 OSS 视频截帧功能直接将视频 URL 转换为图片 URL 后进行比对
     *
     * @param videoUrl         训练视频 (视频A)
     * @param licensedVideoUrl 授权视频 (视频B)
     * @return 异步返回比对结果，true: 同一个人, false: 不是同一个人
     */
    public CompletableFuture<Boolean> verifyFaceMatch(String videoUrl, String licensedVideoUrl) {
        String sourceImageURL = convertVideoToFrameUrl(videoUrl);
        String targetImageURL = convertVideoToFrameUrl(licensedVideoUrl);

        log.info("发起人脸比对, Source: {}, Target: {}", sourceImageURL, targetImageURL);

        CompareFacesRequest request = CompareFacesRequest.builder()
                .sourceImageValue(sourceImageURL)
                .targetImageValue(targetImageURL)
                .build();

        return cloudAuthClient.compareFaces(request).thenApply(response -> {
            if (response.getBody() == null || response.getBody().getData() == null) {
                log.error("人脸比对失败：返回数据为空");
                return false;
            }
            Float score = response.getBody().getData().getSimilarityScore();
            log.info("人脸比对相似度得分: {}", score);
            // 得分阈值：一般70分以上可认为判定为同一人，可根据实际业务严格程度调节
            return score != null && score >= 70.0f;
        }).exceptionally(ex -> {
            log.error("人脸比对接口调用异常", ex);
            return false;
        });
    }

    /**
     * 视频转音频文本 (ASR) - 录音文件识别
     * 阿里录音文件识别 API 需要先提交任务获取 TaskId，然后再轮询结果。
     */
    public CompletableFuture<String> extractVideoText(String licensedVideoUrl) {
        String asrAppKey = aliyunProperties.getAsr().getAppKey();

        return CompletableFuture.supplyAsync(() -> {
            try {
                // 构建提交任务请求 (SubmitTask)
                CommonRequest request = new CommonRequest();
                request.setSysProtocol(ProtocolType.HTTPS); // 强制使用 HTTPS 协议，避免 80 端口拒绝连接
                request.setDomain("filetrans.cn-shanghai.aliyuncs.com");
                request.setVersion("2018-08-17");
                request.setAction("SubmitTask");
                request.setMethod(MethodType.POST);

                JSONObject task = new JSONObject();
                task.put("appkey", asrAppKey);
                task.put("file_link", licensedVideoUrl);
                task.put("version", "4.0"); // 录音文件识别推荐使用4.0版本
                task.put("enable_words", false); // 不需要字粒度信息，只要句子

                request.putBodyParameter("Task", task.toJSONString());

                log.info("开始提交视频转写任务, URL: {}", licensedVideoUrl);
                CommonResponse response = nlsClient.getCommonResponse(request);
                JSONObject result = JSON.parseObject(response.getData());
                String statusText = result.getString("StatusText");

                if ("SUCCESS".equalsIgnoreCase(statusText)) {
                    String taskId = result.getString("TaskId");
                    log.info("转写任务提交成功, TaskId: {}", taskId);
                    return taskId;
                } else {
                    throw new RuntimeException("提交视频转文本任务失败: " + response.getData());
                }
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, executor).thenCompose(this::pollTaskResult); // 任务提交成功后链式发起异步轮询
    }

    /**
     * 异步轮询任务执行结果，使用 ScheduledExecutorService 不阻塞工作线程
     */
    private CompletableFuture<String> pollTaskResult(String taskId) {
        CompletableFuture<String> future = new CompletableFuture<>();
        schedulePoll(taskId, future, 0);
        return future;
    }

    private void schedulePoll(String taskId, CompletableFuture<String> future, int attempts) {
        // 设置超时限制：重试 120 次，每次间隔 3 秒，合计约 6 分钟
        if (attempts > 120) {
            future.completeExceptionally(new TimeoutException("视频转文本任务轮询超时, TaskId: " + taskId));
            return;
        }

        scheduler.schedule(() -> {
            try {
                CommonRequest request = new CommonRequest();
                request.setSysProtocol(ProtocolType.HTTPS); // 强制使用 HTTPS 协议
                request.setDomain("filetrans.cn-shanghai.aliyuncs.com");
                request.setVersion("2018-08-17");
                request.setAction("GetTaskResult");
                request.setMethod(MethodType.GET);
                request.putQueryParameter("TaskId", taskId);

                CommonResponse response = nlsClient.getCommonResponse(request);
                JSONObject json = JSON.parseObject(response.getData());
                String statusText = json.getString("StatusText");

                if ("SUCCESS".equalsIgnoreCase(statusText)) {
                    // 转写完成，解析拼接文本
                    JSONObject result = json.getJSONObject("Result");
                    JSONArray sentences = result.getJSONArray("Sentences");
                    StringBuilder transcript = new StringBuilder();
                    if (sentences != null) {
                        for (int i = 0; i < sentences.size(); i++) {
                            JSONObject sentence = sentences.getJSONObject(i);
                            transcript.append(sentence.getString("Text"));
                        }
                    }
                    log.info("视频转写任务完成, TaskId: {}", taskId);
                    future.complete(transcript.toString());

                } else if ("RUNNING".equalsIgnoreCase(statusText) || "QUEUEING".equalsIgnoreCase(statusText)) {
                    // 还在排队或执行中，进入下一次轮询调度
                    schedulePoll(taskId, future, attempts + 1);
                } else {
                    // 任务执行失败
                    future.completeExceptionally(new RuntimeException("任务转写失败: " + response.getData()));
                }
            } catch (Exception e) {
                log.error("轮询转写结果异常, TaskId: " + taskId, e);
                // 遇到网络波动异常依然重试
                schedulePoll(taskId, future, attempts + 1);
            }
        }, 3, TimeUnit.SECONDS); // 每3秒轮询一次
    }
}