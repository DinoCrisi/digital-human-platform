package com.lingying.digitalhuman.core.mq.msg;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 视频生成
 *
 * @since: 2026/5/12
 */
@Data
public class VideoGenerationTaskPayload {
    /**
     * 视频生成作品记录ID
     */
    private Long projectId;
    /**
     * 用户ID
     */
    private Long userId;

    /**
     * sse连接id
     **/
    private String sseId;
}