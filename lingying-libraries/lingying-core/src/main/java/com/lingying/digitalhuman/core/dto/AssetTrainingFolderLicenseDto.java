package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serializable;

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
@Accessors(chain = true)
@TableName("t_asset_training_folder")
@Schema(name = "AssetTrainingFolderLicenseDto", description = "训练视频文件夹表")
public class AssetTrainingFolderLicenseDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * SSE连接建立时提供的ID
     **/
    @Schema(description = "SSE连接建立时提供的ID")
    private String sseId;

    @Schema(description = "文件夹ID")
    private Long folderId;

    @Schema(description = "训练视频ID")
    private Long videoId;

    @Schema(description = "授权视频url")
    private String licensedVideoUrl;

}
