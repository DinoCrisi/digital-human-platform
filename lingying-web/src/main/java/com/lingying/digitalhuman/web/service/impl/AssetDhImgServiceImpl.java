package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.core.entity.AssetDhImg;
import com.lingying.digitalhuman.web.mapper.AssetDhImgMapper;
import com.lingying.digitalhuman.web.service.IAssetDhImgService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class AssetDhImgServiceImpl extends ServiceImpl<AssetDhImgMapper, AssetDhImg> implements IAssetDhImgService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceImagesForDh(Long dhId, String mainUrl, List<String> otherUrls) {
        if (dhId == null) {
            return;
        }
        this.remove(new LambdaQueryWrapper<AssetDhImg>().eq(AssetDhImg::getDhId, dhId));

        List<AssetDhImg> rows = new ArrayList<>();
        if (StrUtil.isNotBlank(mainUrl)) {
            AssetDhImg main = new AssetDhImg();
            main.setDhId(dhId);
            main.setImgUrl(mainUrl.trim());
            main.setIsMain(1);
            rows.add(main);
        }
        if (CollUtil.isNotEmpty(otherUrls)) {
            for (String url : otherUrls) {
                if (StrUtil.isBlank(url)) {
                    continue;
                }
                String trimmed = url.trim();
                if (StrUtil.isNotBlank(mainUrl) && trimmed.equals(mainUrl.trim())) {
                    continue;
                }
                AssetDhImg other = new AssetDhImg();
                other.setDhId(dhId);
                other.setImgUrl(trimmed);
                other.setIsMain(0);
                rows.add(other);
            }
        }
        if (!rows.isEmpty()) {
            this.saveBatch(rows);
        }
    }
}
