package com.lingying.digitalhuman.schedule.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.schedule.mapper.VideoProjectMapper;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 视频作品表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-06
 */
@Service
public class VideoProjectServiceImpl extends ServiceImpl<VideoProjectMapper, VideoProject> implements IVideoProjectService {

    @Override
    public void updateAudioUrl(Long trainingVideoId, String ossAudioUrl) {
        this.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getTrainingVideoId, trainingVideoId)
                .isNull(VideoProject::getResultAudioUrl)
                .set(VideoProject::getResultAudioUrl, ossAudioUrl)
        );
    }
}
