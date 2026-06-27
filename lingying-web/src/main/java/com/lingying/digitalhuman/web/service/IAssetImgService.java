package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.dto.OptimizeImageDto;
import com.lingying.digitalhuman.core.dto.TextGenImageDto;
import com.lingying.digitalhuman.core.entity.AssetImg;
import com.lingying.digitalhuman.core.vo.AssetImgTaskVo;

/**
 * 图片生成任务表 服务类
 */
public interface IAssetImgService extends IService<AssetImg> {

    /**
     * 提交文生图任务，返回任务 ID
     */
    String submitTextGenImage(TextGenImageDto info);

    /**
     * 提交图片优化任务，返回任务 ID
     */
    String submitOptimizeImage(OptimizeImageDto info);

    /**
     * 查询文生图任务状态
     */
    AssetImgTaskVo getImageTask(Long taskId);
}
