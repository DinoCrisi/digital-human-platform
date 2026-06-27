package com.lingying.digitalhuman.web.service;

import com.lingying.digitalhuman.core.dto.SalesCreativeVideoSubmitDto;

/**
 * 销售创作台一体化视频任务。
 */
public interface ISalesCreativeVideoService {

    /**
     * 提交销售创作一体化任务，返回作品 ID。
     */
    String submit(SalesCreativeVideoSubmitDto dto);
}
