package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.AssetDhImg;

import java.util.List;

/**
 * 数字人参考图片服务。
 */
public interface IAssetDhImgService extends IService<AssetDhImg> {

    /**
     * 替换某数字人的全部参考图（先删后插）。
     *
     * @param dhId      数字人 ID
     * @param mainUrl   主图 URL（is_main=1）
     * @param otherUrls 辅图 URL（is_main=0），可为空
     */
    void replaceImagesForDh(Long dhId, String mainUrl, List<String> otherUrls);
}
