package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AudioSynthesis;
import com.lingying.digitalhuman.core.vo.*;
import com.lingying.digitalhuman.idempotent.Idempotent;
import com.lingying.digitalhuman.tmpfeaturelimit.ConsumeMode;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimit;
import com.lingying.digitalhuman.web.service.IAudioSynthesisService;
import com.lingying.digitalhuman.web.service.IVideoProjectService;
import com.lingying.digitalhuman.web.service.VideoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "视频作品管理", description = "管理用户生成的视频作品及其库")
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/bizVideoProject")
public class VideoProjectController {

    @Resource
    VideoService baseService;

    @Operation(summary = "我的作品列表", description = "分页查询或根据条件筛选用户的作品库")
    @PostMapping("list")
    public VideoProjectLibraryVo list(@RequestBody VideoProjectQueryDto query) {
        return baseService.listProjects(query);
    }

    @Operation(summary = "删除作品", description = "从我的作品中删除指定的项目")
    @PostMapping("delete")
    public VideoProjectLibraryVo delete(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody VideoProjectDeleteDto info) {
        return baseService.deleteVideo(info);

    }

    @Operation(summary = "合成音频（返回任务ID）", description = "返回任务ID，前端可通过SSE连接监听结果")
    @PostMapping("syntheticAudio")
    public R<String> syntheticAudio(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AudioSynthesisFastDto info) {
        return R.ok(String.valueOf(baseService.submitSynthesisTask(info)));
    }

    @Operation(summary = "音频合成结果查询（轮询兜底）", description = "供前端轮询使用的兜底接口")
    @PostMapping("audioTask")
    public AudioSynthesisResultVo audioTask(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AudioSynthesisResultQueryDto info) {
        return baseService.audioTask(info);
    }

    @Operation(summary = "生成视频（快速创作）", description = "提交视频生成任务，内部包含点数校验")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("fastVideo")
    public void fastVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody FastVideoProjectDto info) {
        baseService.fastVideo(info);
    }

    @Operation(summary = "生成视频（快速创作v2）", description = "新上传需先训练训练视频；与常规创作共用 Duix 文案口播生成，不依赖预合成音频。返回作品ID")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("fastVideoV2")
    public R<String> fastVideoV2(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody FastVideoProjectV2Dto info) {
        return R.ok(baseService.fastVideoV2(info));
    }

    @Operation(summary = "编辑视频", description = "编辑视频")
    @PostMapping("editVideo")
    public void editVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody VideoProjectUpdateDto info) {
        baseService.editVideo(info);
    }

    /*下面是新接口*/

    @Operation(summary = "生成视频（常规创作）", description = "提交视频生成任务，内部包含点数校验")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.GEN_VIDEO_NORMAL_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("genVideo")
    public R<String> genVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody NormalVideoProjectDto info) {
        return R.ok(baseService.genVideo(info));
    }

    @Operation(summary = "视频合成结果查询", description = "视频合成结果查询")
    @PostMapping("videoTask")
    public VideoProjectTaskVo videoTask(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody VideoProjectTaskDto info) {
        return baseService.videoTask(info);
    }

    @Operation(summary = "视频作品任务状态批量查询", description = "按 ID 列表查询视频作品任务状态，供前端轮询/SSE 兜底")
    @PostMapping("taskStatus")
    public List<VideoProjectTaskStatusVo> taskStatus(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody TaskStatusBatchQueryDto query) {
        return baseService.listTaskStatus(query);
    }

    @Operation(summary = "保存草稿", description = "保存草稿")
    @PostMapping("saveDraft")
    public void saveDraft(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody VideoDraftSaveDto info) {
        baseService.saveDraft(info);
    }

    @Operation(summary = "草稿列表", description = "草稿列表")
    @PostMapping("draftList")
    public List<VideoDraftVo> draftList(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody VideoDraftQueryDto info) {
        return baseService.draftList(info);
    }

    @Operation(summary = "作品重试", description = "作品生成失败后重试：mode 支持 auto/forceNormal/forceV2（forceFast 已废弃）")
    @PostMapping("retry")
    public R<String> retry(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody VideoProjectRetryDto info
    ) {
        return R.ok(baseService.retry(info));
    }

}