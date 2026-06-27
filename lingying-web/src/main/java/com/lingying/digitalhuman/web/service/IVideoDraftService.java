package com.lingying.digitalhuman.web.service;

import com.lingying.digitalhuman.core.dto.VideoDraftQueryDto;
import com.lingying.digitalhuman.core.dto.VideoDraftSaveDto;
import com.lingying.digitalhuman.core.entity.VideoDraft;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.vo.VideoDraftVo;

import java.util.List;

/**
 * <p>
 * 视频创作草稿表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
public interface IVideoDraftService extends IService<VideoDraft> {

    /**
     * 保存草稿
     * @param:
     * @since: 2026/5/14
     */
    void saveDraft(VideoDraftSaveDto info);

    /**
     * 草稿列表
     **/
    List<VideoDraftVo> draftList(VideoDraftQueryDto info);

}
