package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 训练视频批量认证结果
 *
 * @since: 2026/5/6
 */
@Accessors(chain = true)
@Data
public class TrainingLicenceBatchResult {

    /**
     * 成功数量
     **/
    @Schema(description = "成功数量")
    private Integer successCount;

    /**
     * 失败数量
     **/
    @Schema(description = "失败数量")
    private Integer failCount;

    /**
     * 失败的视频ID列表
     **/
    @Schema(description = "失败的视频ID列表")
    private List<String> failVideoIds;

}
