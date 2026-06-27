package com.lingying.digitalhuman.schedule.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.core.entity.AssetDhImg;
import com.lingying.digitalhuman.schedule.mapper.AssetDhImgMapper;
import com.lingying.digitalhuman.schedule.service.IAssetDhImgService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class AssetDhImgServiceImpl extends ServiceImpl<AssetDhImgMapper, AssetDhImg> implements IAssetDhImgService {

    @Override
    public List<String> listReferenceImageUrls(Long dhId, String coverUrl) {
        List<AssetDhImg> imgs = this.list(new LambdaQueryWrapper<AssetDhImg>()
                .eq(AssetDhImg::getDhId, dhId)
                .orderByDesc(AssetDhImg::getIsMain)
                .orderByAsc(AssetDhImg::getId));
        List<String> urls = new ArrayList<>();
        if (imgs != null) {
            imgs.stream()
                    .sorted(Comparator.comparing((AssetDhImg i) -> i.getIsMain() != null && i.getIsMain() == 1 ? 0 : 1)
                            .thenComparing(AssetDhImg::getId, Comparator.nullsLast(Long::compareTo)))
                    .forEach(img -> {
                        if (StrUtil.isNotBlank(img.getImgUrl())) {
                            String trimmed = img.getImgUrl().trim();
                            if (!urls.contains(trimmed)) {
                                urls.add(trimmed);
                            }
                        }
                    });
        }
        if (urls.isEmpty() && StrUtil.isNotBlank(coverUrl)) {
            urls.add(coverUrl.trim());
        }
        return urls;
    }
}
