package com.lingying.digitalhuman.web.service;

import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AudioSynthesis;
import com.lingying.digitalhuman.core.vo.*;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 视频生成服务
 * @since: 2026/5/11
 */
@Service
public class VideoService {

    @Resource
    IVideoProjectService videoProjectService;

    @Resource
    IVideoDraftService videoDraftService;

    @Resource
    IAudioSynthesisService audioSynthesisService;

    public VideoProjectLibraryVo listProjects(VideoProjectQueryDto query) {
        return videoProjectService.listProjects(query);
    }

    public VideoProjectLibraryVo deleteVideo(VideoProjectDeleteDto info) {
        videoProjectService.deleteProject(info);
        VideoProjectQueryDto refreshQuery = new VideoProjectQueryDto();
        refreshQuery.setCurrent(1L);
        refreshQuery.setSize(30L);
        return videoProjectService.listProjects(refreshQuery);
    }

    public Long submitSynthesisTask(AudioSynthesisFastDto info) {
        return audioSynthesisService.submitSynthesisTask(info);
    }

    public AudioSynthesisResultVo audioTask(AudioSynthesisResultQueryDto info) {
        AudioSynthesis entity = audioSynthesisService.getById(info.getId());
        AudioSynthesisResultVo vo = new AudioSynthesisResultVo();
        if (entity != null) {
            vo.setStatus(entity.getStatus());
            AudioSynthesisFastVo infoVo = new AudioSynthesisFastVo();
            infoVo.setId(entity.getId());
            infoVo.setResultAudioUrl(entity.getResultAudioUrl());
            infoVo.setStatus(entity.getStatus());
            infoVo.setErrorMsg(entity.getErrorMsg());
            infoVo.setDuration(entity.getDuration());
            vo.setInfo(infoVo);
        }
        return vo;
    }

    /**
     * 生成视频（快速创作）
     *
     * @param:
     * @since: 2026/5/13
     */
    public void fastVideo(FastVideoProjectDto info) {
        videoProjectService.fastVideo(info);
    }

    public String genVideo(NormalVideoProjectDto info) {
        return videoProjectService.genVideo(info);
    }

    /**
     * 编辑视频
     *
     * @param:
     * @since: 2026/5/13
     */
    public void editVideo(VideoProjectUpdateDto info) {
        videoProjectService.editVideo(info);

    }

    /**
     * 保存草稿
     *
     * @param:
     * @since: 2026/5/14
     */
    public void saveDraft(VideoDraftSaveDto info) {
        videoDraftService.saveDraft(info);
    }

    /**
     * 草稿列表
     **/
    public List<VideoDraftVo> draftList(VideoDraftQueryDto info) {
        info.setUserId(SecurityUtils.getUserId());
        return videoDraftService.draftList(info);
    }

    /**
     * 视频合成结果查询
     *
     * @param:
     * @since: 2026/5/15
     */
    public VideoProjectTaskVo videoTask(VideoProjectTaskDto info) {
        return videoProjectService.videoTask(info);
    }

    /**
     * 按 ID 列表批量查询视频作品任务状态
     */
    public List<VideoProjectTaskStatusVo> listTaskStatus(TaskStatusBatchQueryDto query) {
        return videoProjectService.listTaskStatus(query);
    }

    /**
     * 生成视频（快速创作v2
     *
     * @param:
     * @since: 2026/5/20
     */
    public String fastVideoV2(FastVideoProjectV2Dto info) {
        return videoProjectService.fastVideoV2(info);
    }

    public String retry(VideoProjectRetryDto info) {
        return videoProjectService.retry(info);
    }
}