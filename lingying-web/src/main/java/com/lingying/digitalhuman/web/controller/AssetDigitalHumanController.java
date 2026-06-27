package com.lingying.digitalhuman.web.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanTaskStatusVo;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.web.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import com.lingying.digitalhuman.tmpfeaturelimit.ConsumeMode;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimit;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 * 数字人形象表 前端控制器
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Validated
@RestController
@RequestMapping("/web/assetDigitalHuman")
public class AssetDigitalHumanController {

    @Resource
    IAssetDigitalHumanService baseService;

    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.VIDEO_GEN_DH_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @Operation(summary = "视频生数字人", description = "通过训练视频生成数字人")
    @PostMapping("videoGenDH")
    public R<String> videoGenDH(
            @Validated
            @NotNull(message = "视频生数字人信息不能为空")
            @RequestBody VideoGenDHDto info) {
        return R.ok(baseService.videoGenDH(info));
    }

    @Operation(summary = "数字人列表", description = "查询用户拥有的数字人列表")
    @PostMapping("dhList")
    public Page<AssetDigitalHumanVo> dhList(
            @Validated
            @RequestBody DigitalHumanQueryDto query) {
        return baseService.dhList(query);
    }

    @Operation(summary = "删除数字人", description = "删除数字人")
    @PostMapping("deleteDH")
    public void deleteDH(
            @Validated
            @NotNull(message = "数字人信息不能为空")
            @RequestBody DigitalHumanDeleteDto info) {
        baseService.deleteDH(info);
    }

    @Operation(summary = "编辑数字人", description = "修改数字人名称")
    @PostMapping("editDH")
    public void editDH(@Valid @RequestBody DigitalHumanUpdateDto info) {
        baseService.editDH(info);
    }

    @Operation(summary = "推荐数字人", description = "推荐数字人")
    @PostMapping("recommendedDH")
    public List<AssetDigitalHumanVo> recommendedDH() {
        return baseService.recommendDH(SecurityUtils.getUserId());
    }

    @Operation(summary = "文字生数字人", description = "基于 AI 人像图生视频并训练 Duix 数字人，异步任务，结果通过 SSE(dh_gen_result) 推送")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.TEXT_GEN_DH_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("textGenDH")
    public R<Long> textGenDH(@Valid @RequestBody TextGenDHDto info) {
        return R.ok(baseService.textGenDH(info));
    }

    @Operation(summary = "图生数字人", description = "用户上传真人照片（正脸+多角度）→ 图生视频 → Duix 训练，异步任务，结果通过 SSE(dh_gen_result) 推送；授权视频字段预留")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.IMG_GEN_DH_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("imgGenDH")
    public R<Long> imgGenDH(@Valid @RequestBody ImgGenDHDto info) {
        return R.ok(baseService.imgGenDH(info));
    }

    @Operation(summary = "图片AI优化", description = "提交图片优化任务，复用 common/imageTask 轮询状态")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.IMG_OPTIMIZE_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("optimizeImage")
    public R<String> optimizeImage(@Valid @RequestBody OptimizeImageDto info) {
        return R.ok(baseService.optimizeImage(info));
    }

    @Operation(summary = "数字人重试", description = "失败后重试：restart（默认）文生/图生会清理火山中间态并重新图生视频；resume 仅建议视频生（训练视频已在 OSS）续跑 Duix")
    @PostMapping("retry")
    public R<String> retry(@Valid @RequestBody DigitalHumanRetryDto info) {
        return R.ok(baseService.retry(info));
    }

    @Operation(summary = "数字人任务状态批量查询", description = "按 ID 列表查询数字人任务状态，供前端轮询/SSE 兜底")
    @PostMapping("taskStatus")
    public List<AssetDigitalHumanTaskStatusVo> taskStatus(@Valid @RequestBody TaskStatusBatchQueryDto query) {
        return baseService.listTaskStatus(query);
    }

}
