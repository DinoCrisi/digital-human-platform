package com.lingying.digitalhuman.core.mapstruct;

import com.lingying.digitalhuman.core.dto.DigitalHumanQueryDto;
import com.lingying.digitalhuman.core.dto.VideoGenDHDto;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.vo.VideoProjectVo;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * 数字人转换器
 *
 * @since: 2026/4/30
 */
@Mapper(componentModel = "spring")
public interface DigitalHumanConvert {

    AssetDigitalHuman toEntity(VideoGenDHDto dto);
}
