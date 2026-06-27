package com.lingying.digitalhuman.core.mapstruct;

import com.lingying.digitalhuman.core.dto.NormalVideoProjectDto;
import com.lingying.digitalhuman.core.dto.VideoDraftSaveDto;
import com.lingying.digitalhuman.core.entity.VideoDraft;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.vo.VideoDraftVo;
import com.lingying.digitalhuman.core.vo.VideoProjectVo;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * 视频草稿转换器
 *
 * @since: 2026/4/30
 */
@Mapper(componentModel = "spring")
public interface VideoDraftConvert {

    VideoDraft toEntity(VideoDraftSaveDto info);

    List<VideoDraftVo> toEntity(List<VideoDraft> list);
}
