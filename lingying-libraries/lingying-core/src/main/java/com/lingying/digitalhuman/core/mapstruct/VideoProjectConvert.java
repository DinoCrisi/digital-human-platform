package com.lingying.digitalhuman.core.mapstruct;

import com.lingying.digitalhuman.core.dto.NormalVideoProjectDto;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.core.vo.VideoProjectTaskStatusVo;
import com.lingying.digitalhuman.core.vo.VideoProjectTaskVo;
import com.lingying.digitalhuman.core.vo.VideoProjectVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 训练视频转换器
 *
 * @since: 2026/4/30
 */
@Mapper(componentModel = "spring", imports = {com.lingying.digitalhuman.core.json.FailReasonCodec.class})
public interface VideoProjectConvert {

    @Mapping(target = "reason", expression = "java(resolveReasonForDisplay(po))")
    @Mapping(target = "failReason", expression = "java(resolveReasonForDisplay(po))")
    VideoProjectVo toVo(VideoProject po);

    List<VideoProjectVo> toVo(List<VideoProject> po);

    VideoProject toEntity(NormalVideoProjectDto info);

    VideoProjectTaskVo toTaskVo(VideoProject video);

    @Mapping(target = "errorMsg", expression = "java(resolveReasonForDisplay(po))")
    VideoProjectTaskStatusVo toTaskStatusVo(VideoProject po);

    List<VideoProjectTaskStatusVo> toTaskStatusVo(List<VideoProject> po);

    default String resolveReasonForDisplay(VideoProject po) {
        if (po == null || po.getStatus() == null) {
            return null;
        }
        // 只有失败态才展示失败原因，避免排队/生成中被默认文案误导成“失败”
        if (!java.util.Objects.equals(po.getStatus(), VideoProjectStatus.FAILURE.getCode())) {
            return null;
        }
        return com.lingying.digitalhuman.core.json.FailReasonCodec.resolveUserReason(po.getReason());
    }
}
