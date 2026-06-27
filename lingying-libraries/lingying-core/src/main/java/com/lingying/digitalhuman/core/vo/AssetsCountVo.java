package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 资产统计
 * @since: 2026/5/8
 */
@Accessors(chain = true)
@Data
public class AssetsCountVo {

    @Schema(description = "训练视频数量")
    private Long trainingVideoCount;

    @Schema(description = "数字人形象数量")
    private Long digitalHumanCount;

    @Schema(description = "音色数量")
    private Long voiceCount;

    @Schema(description = "我的作品数量")
    private Long videoProjectCount;

}
