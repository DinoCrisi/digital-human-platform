package com.lingying.digitalhuman.core.mapstruct;

import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetTrainingFolder;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * 训练视频转换器
 *
 * @since: 2026/4/30
 */
@Mapper(componentModel = "spring")
public interface AssetTrainingVideoConvert {

    List<AssetTrainingVideoVo> toVo(List<AssetTrainingVideo> dto);


    AssetTrainingVideo toEntity(AssetTrainingVideoSaveDto info);
}
