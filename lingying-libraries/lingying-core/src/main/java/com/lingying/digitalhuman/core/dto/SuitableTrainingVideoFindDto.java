package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 寻找最合适的训练视频
 *
 * @since: 2026/5/20
 */
@Accessors(chain = true)
@Data
public class SuitableTrainingVideoFindDto {

    /**
     * 训练视频文件夹ID
     **/
    @Schema(description = "训练视频文件夹ID")
    private Long folderId;

}
