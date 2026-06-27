package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.core.dto.VideoDraftQueryDto;
import com.lingying.digitalhuman.core.dto.VideoDraftSaveDto;
import com.lingying.digitalhuman.core.entity.VideoDraft;
import com.lingying.digitalhuman.core.mapstruct.VideoDraftConvert;
import com.lingying.digitalhuman.core.vo.VideoDraftVo;
import com.lingying.digitalhuman.web.mapper.VideoDraftMapper;
import com.lingying.digitalhuman.web.service.IVideoDraftService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 视频创作草稿表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Service
public class VideoDraftServiceImpl extends ServiceImpl<VideoDraftMapper, VideoDraft> implements IVideoDraftService {

    @Resource
    VideoDraftConvert convert;

    @Override
    public void saveDraft(VideoDraftSaveDto info) {
        VideoDraft draft = convert.toEntity(info);
        this.save(draft);
    }

    @Override
    public List<VideoDraftVo> draftList(VideoDraftQueryDto info) {
        return convert.toEntity(this.list(new LambdaQueryWrapper<VideoDraft>()
                .eq(info.getUserId() != null, VideoDraft::getUserId, info.getUserId())
                .like(StrUtil.isNotEmpty(info.getTitle()), VideoDraft::getTitle, info.getTitle())
        ));
    }

}
