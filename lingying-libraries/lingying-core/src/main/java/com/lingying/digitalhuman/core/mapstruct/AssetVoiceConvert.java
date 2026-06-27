package com.lingying.digitalhuman.core.mapstruct;

import com.lingying.digitalhuman.core.dto.AssetTrainingVideoSaveDto;
import com.lingying.digitalhuman.core.dto.AssetVoiceSaveDto;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * 音色转换器
 *
 * @since: 2026/4/30
 */
@Mapper(componentModel = "spring")
public interface AssetVoiceConvert {


    AssetVoice toEntity(AssetVoiceSaveDto dto);
}
