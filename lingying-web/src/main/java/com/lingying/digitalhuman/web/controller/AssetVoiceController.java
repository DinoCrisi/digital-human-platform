package com.lingying.digitalhuman.web.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.vo.AssetVoiceVo;
import com.lingying.digitalhuman.web.service.IAssetVoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 音色库表 前端控制器
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Tag(name = "音色管理", description = "负责音色资源的维护、分页查询及数字人绑定业务")
@Validated
@RestController
@RequestMapping("/web/assetVoice")
public class AssetVoiceController {

    @Resource
    private IAssetVoiceService baseService;

    /**
     * 新增音色
     */
    @Operation(summary = "新增音色", description = "接收音色配置信息并持久化到音色库")
    @PostMapping("addVoice")
    public void addVoice(
            @Validated
            @NotNull(message = "音色信息不能为空")
            @RequestBody AssetVoiceSaveDto info) {
        baseService.addVoice(info);
    }

    /**
     * 音色列表
     */
    @Operation(summary = "获取音色分页列表", description = "支持根据组合条件进行音色数据的筛选与分页展示")
    @PostMapping("listVoice")
    public Page<AssetVoiceVo> listVoice(
            @Validated
            @RequestBody AssetVoiceQueryDto query) {
        return baseService.listVoice(query);
    }

    /**
     * 删除音色
     */
    @Operation(summary = "删除音色", description = "物理删除指定的音色资源（请谨慎操作）")
    @PostMapping("deleteVoice")
    public void deleteVoice(
            @Validated
            @NotNull(message = "音色信息不能为空")
            @RequestBody AssetVoiceDeleteDto info) {
        baseService.deleteVoice(info);
    }

    /**
     * 编辑音色
     */
    @Operation(summary = "编辑音色", description = "修改音色名称")
    @PostMapping("editVoice")
    public void editVoice(@Valid @RequestBody AssetVoiceUpdateDto info) {
        baseService.editVoice(info);
    }

    /**
     * 绑定数字人（批量解绑和绑定）
     */
    @Operation(summary = "数字人绑定", description = "数字人绑定")
    @PostMapping("bindDigitalHuman")
    public void bindDigitalHuman(
            @Validated
            @NotNull(message = "音色绑定数字人信息不能为空")
            @RequestBody AssetVoiceBindDto info) {
        baseService.bindDigitalHuman(info);
    }

    /**
     * 解绑数字人（单个）
     */
    @Operation(summary = "解除数字人绑定", description = "针对特定音色解除与单个数字人的关联")
    @PostMapping("unbindDigitalHuman")
    public void unbindDigitalHuman(
            @Validated
            @NotNull(message = "音色解绑信息不能为空")
            @RequestBody AssetVoiceUnbindDto info) {
        baseService.unbindDigitalHuman(info);
    }
}