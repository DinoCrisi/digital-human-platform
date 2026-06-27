package com.lingying.digitalhuman.core.mq.msg;

import cn.hutool.core.util.ObjUtil;
import lombok.Data;

@Data
public class VideoResultNotifyMsg {

    /**
     * 用来找到前端的sse连接（legacy：从 userId|clientId 解析 userId；优先使用 {@link #userId}）
     **/
    private String sseId;

    /**
     * 任务所属用户 ID；Duix 回调等场景以 DB owner 为准，勿信任 URL 上的 sseId。
     */
    private Long userId;
    /**
     * 任务ID (对应视频项目的ID)
     */
    private String taskId;
    /**
     * 状态: 0 生成中 1 成功 2 失败
     */
    private Integer status;
    /**
     * 失败原因
     */
    private String reason;
    /**
     * 失败原因（详细）
     */
    private String reasonDetail;

    /**
     * 生成的视频url
     **/
    private String videoUrl;

    /**
     * 生成开始时间（视频结束排队开始生成）
     **/
    private String generatorStartTime;

    /**
     * 视频生成时长预估（单位秒）
     **/
    private Long generatorTotalTime;

    /**
     * 视频时长
     **/
    private String duration;

    public boolean isSuccess() {
        return ObjUtil.equals(status, 1);
    }
}