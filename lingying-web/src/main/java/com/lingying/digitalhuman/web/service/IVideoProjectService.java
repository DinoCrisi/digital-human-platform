package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.vo.VideoProjectLibraryVo;
import com.lingying.digitalhuman.core.vo.VideoProjectTaskStatusVo;
import com.lingying.digitalhuman.core.vo.VideoProjectTaskVo;
import com.lingying.digitalhuman.core.vo.VideoProjectVo;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public interface IVideoProjectService extends IService<VideoProject> {

    /**
     * 快速视频创作
     * @param: info 视频创作信息
     * @since: 2026/5/6
     */
    void fastVideo(FastVideoProjectDto info);

    /**
     * 快速创作 v2：与常规创作共用 Duix 文案驱动生成；新上传训练视频时先训练，成功后自动投视频生成。
     */
    String fastVideoV2(FastVideoProjectV2Dto info);

    /**
     * 视频作品列表查询
     * @param: query 查询条件
     * @since: 2026/5/6
     */
    VideoProjectLibraryVo listProjects(VideoProjectQueryDto query);

    /**
     * 删除视频作品
     * @param: 信息
     * @since: 2026/5/6
     */
    void deleteProject(VideoProjectDeleteDto info);

    /**
     * 视频制作
     * @param:
     * @since: 2026/5/11
     */
    String genVideo(NormalVideoProjectDto info);

    /**
     * 编辑视频
     *
     * @param:
     * @since: 2026/5/13
     */
    void editVideo(VideoProjectUpdateDto info);

    /**
     * 视频合成结果查询
     * @param:
     * @since: 2026/5/15
     */
    VideoProjectTaskVo videoTask(VideoProjectTaskDto info);

    /**
     * 按 ID 列表批量查询视频作品任务状态（轮询/SSE 兜底）
     */
    List<VideoProjectTaskStatusVo> listTaskStatus(TaskStatusBatchQueryDto query);

    /**
     * 作品重试（失败后重新发起生成流程）
     */
    String retry(VideoProjectRetryDto info);

    /**
     * 销售创作台：空镜合成成功后，将作品库中的口播原片 URL 替换为合成成片 URL。
     */
    void replaceVideoUrlAfterBrollCompose(Long videoProjectId, String composedVideoUrl);

}