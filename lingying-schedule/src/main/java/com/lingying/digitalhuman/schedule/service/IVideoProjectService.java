package com.lingying.digitalhuman.schedule.service;

import com.lingying.digitalhuman.core.entity.VideoProject;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 视频作品表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-06
 */
public interface IVideoProjectService extends IService<VideoProject> {

    /**
     * 根据训练视频ID 更新视频作品的音频url
     * @param:
     * @since: 2026/5/22
     */
    void updateAudioUrl(Long trainingVideoId, String ossAudioUrl);
}
