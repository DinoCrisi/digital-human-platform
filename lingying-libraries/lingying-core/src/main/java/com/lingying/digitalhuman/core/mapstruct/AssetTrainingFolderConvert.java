package com.lingying.digitalhuman.core.mapstruct;

import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetTrainingFolder;
import org.mapstruct.Mapper;

/**
 * 训练视频文件夹转换器
 *
 * @since: 2026/4/30
 */
@Mapper(componentModel = "spring")
public interface AssetTrainingFolderConvert {

    AssetTrainingFolder toEntity(AssetTrainingFolderSaveDto dto);

    AssetTrainingFolder toEntity(AssetTrainingFolderBatchLicenseDto dto);

    AssetTrainingFolder toEntity(AssetTrainingFolderDeleteDto dto);

    AssetTrainingFolder toEntity(AssetTrainingFolderUpdateDto dto);


}
