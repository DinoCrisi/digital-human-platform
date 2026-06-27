package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.List;

/**
 * <p>
 * 训练视频文件夹表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_asset_training_folder")
@Schema(name = "AssetTrainingFolderBatchLicenseDto", description = "训练视频文件夹表")
public class AssetTrainingFolderBatchLicenseDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "文件夹ID不能为空")
    @Schema(description = "文件夹ID")
    private Long folderId;

    @NotNull(message = "授权视频列表不能为空")
    @NotEmpty(message = "授权视频列表不能为空")
    @Schema(description = "本次授权视频ID列表")
    private List<Long> videoIds;

    @Schema(description = "授权视频URL（如果选择取消，那么就需要上传新的授权视频）")
    private String licenceVideoUrl;

}
