package com.lingying.digitalhuman.schedule.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.AssetDhImg;

import java.util.List;

public interface IAssetDhImgService extends IService<AssetDhImg> {

    /**
     * 加载参考图 URL：主图在前，辅图在后；无记录时返回 coverUrl 单元素列表。
     */
    List<String> listReferenceImageUrls(Long dhId, String coverUrl);
}
