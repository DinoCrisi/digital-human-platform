package com.lingying.digitalhuman.core.mq.msg;

import cn.hutool.core.util.ObjUtil;
import com.baomidou.mybatisplus.annotation.TableField;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class AudioResultNotify {

    /**
     * 用来找到前端的sse连接（legacy：从 userId|clientId 解析 userId；优先使用 {@link #userId}）
     **/
    private String sseId;

    /**
     * 任务所属用户 ID；Duix 回调等场景以 DB owner 为准，勿信任 URL 上的 sseId。
     */
    private Long userId;
    /**
     * 任务ID (对应BizAudioSynthesis的ID)
     */
    private String taskId;
    /**
     * 状态: 1 成功 2 失败
     */
    private Integer status;
    /**
     * 合成后的音频URL
     */
    private String resultAudioUrl;
    /**
     * 失败原因
     */
    private String reason;
    /**
     * 失败原因（详细）
     */
    private String reasonDetail;
    /**
     * 合成音频时长(秒)
     **/
    private Integer duration;

    public boolean isSuccess() {
        return ObjUtil.equals(status, 1);
    }
}