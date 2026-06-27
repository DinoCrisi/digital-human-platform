package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.vo.AssetTrainingFolderVo;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import com.lingying.digitalhuman.core.vo.TrainingLicenceBatchResult;
import com.lingying.digitalhuman.idempotent.Idempotent;
import com.lingying.digitalhuman.web.service.AssetTrainingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 训练视频文件夹表 前端控制器
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Tag(name = "训练视频管理", description = "负责训练视频文件夹及视频的增删改查与授权")
@Validated
@SaCheckLogin
@RestController
@Slf4j
@RequestMapping
public class AssetTrainingController {

    @Resource
    AssetTrainingService baseService;

    /**
     * 添加文件夹
     */
    @Operation(summary = "添加文件夹", description = "创建一个新的训练视频存放文件夹")
    @PostMapping("folder/add")
    public void addFolder(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingFolderSaveDto info) {
        baseService.addFolder(info);
    }

    /**
     * 删除文件夹
     */
    @Operation(summary = "删除文件夹", description = "根据ID删除指定的文件夹；isDefault=1 的默认文件夹不可删除")
    @PostMapping("folder/delete")
    public void deleteFolder(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingFolderDeleteDto info) {
        baseService.deleteFolder(info);
    }

    /**
     * 编辑文件夹
     */
    @Operation(summary = "编辑文件夹", description = "修改文件夹名称；默认文件夹（isDefault=1）允许改名，不可删除")
    @PostMapping("folder/update")
    public void updateFolder(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingFolderUpdateDto info) {
        baseService.updateFolder(info);
    }

    /**
     * 用户文件夹列表
     */
    @Operation(summary = "用户文件夹列表", description = "分页获取当前用户文件夹列表，含 isDefault（1-默认文件夹，0-普通文件夹）；排序：有训练视频的文件夹优先，再按创建时间倒序")
    @PostMapping("folder/list")
    public Page<AssetTrainingFolderVo> listFolder(
            @Validated
            @RequestBody AssetTrainingFolderQueryDto query) {
        return baseService.listFolder(query);
    }

    /**
     * 训练视频列表
     */
    @Operation(summary = "训练视频列表", description = "获取特定文件夹下的全部视频列表（非分页）；orderBy：1-最近更新 2-最早更新 3-名称排序（默认1）")
    @PostMapping("video/list")
    public Page<AssetTrainingVideoVo> listVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingVideoQueryDto query) {
        return baseService.listVideo(query);
    }

    /**
     * 批量授权
     */
    @Operation(summary = "批量授权", description = "对多个视频进行批量授权处理")
    @PostMapping("video/batchLicense")
    public void videoBatchLicence(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingFolderBatchLicenseDto info) {
        baseService.videoBatchLicence(info);

    }

    /**
     * 单个视频授权
     */
    @Operation(summary = "单个视频授权", description = "对单个视频进行授权处理")
    @PostMapping("video/license")
    public R<String> videoLicense(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingFolderLicenseDto info) {
        return R.ok(baseService.videoLicense(info));
    }

    /**
     * 添加训练视频
     */
    @Operation(summary = "添加训练视频", description = "在指定文件夹下上传或关联新的视频")
    @PostMapping("video/add")
    public void addVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingVideoSaveDto info) {
        baseService.addVideo(info);
    }

    /**
     * 删除训练视频
     */
    @Operation(summary = "删除训练视频", description = "移除指定的训练视频")
    @PostMapping("video/delete")
    public void deleteVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingVideoDeleteDto info) {
        baseService.deleteVideo(info);
    }

    /**
     * 编辑训练视频
     */
    @Operation(summary = "编辑训练视频", description = "修改训练视频名称")
    @PostMapping("video/edit")
    public void editVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingVideoUpdateDto info) {
        baseService.editVideo(info);
    }

    @Operation(summary = "训练视频重试", description = "训练失败后重试训练任务，返回任务ID")
    @PostMapping("video/retry")
    public R<String> retryVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody AssetTrainingVideoRetryDto info) {
        return R.ok(baseService.retryVideo(info));
    }

    /**
     * 寻找合适的训练视频
     */
    @Operation(summary = "寻找合适的训练视频", description = "返回文件夹内时长最长且训练成功的训练视频，含音色名称")
    @PostMapping("video/findSuitableVideo")
    public AssetTrainingVideoVo findSuitableVideo(
            @Validated
            @NotNull(message = "请求参数不能为空")
            @RequestBody SuitableTrainingVideoFindDto info) {
        return baseService.findSuitableVideo(info);
    }
}