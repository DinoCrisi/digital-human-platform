package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 快速创作 v2：训练视频在调度侧训练流程结束（成功或失败），用于触发作品补全或失败收尾。
 */
@Data
public class FastVideoV2TrainingDonePayload {

    private Long trainingVideoId;

    private Boolean success;

    private String reason;
}
