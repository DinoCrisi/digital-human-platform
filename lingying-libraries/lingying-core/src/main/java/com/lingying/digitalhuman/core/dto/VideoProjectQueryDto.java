package com.lingying.digitalhuman.core.dto;

import com.lingying.digitalhuman.core.base.BasePageDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * <p>
 * 视频作品表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(name = "VideoProjectQueryDto", description = "视频作品表")
public class VideoProjectQueryDto extends BasePageDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 作品库列表默认每页 30 条，与前端滚动加载约定一致 */
    public VideoProjectQueryDto() {
        setSize(30L);
    }

    @Schema(description = "搜索关键词")
    private String keyword;

    @Schema(description = "时间排序 0 倒叙 1 正序")
    private Integer timeOrder;
}
