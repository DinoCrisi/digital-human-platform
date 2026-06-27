package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimit;
import com.lingying.digitalhuman.web.dto.SalesBrollComposeRequest;
import com.lingying.digitalhuman.web.dto.SalesBrollComposeResult;
import com.lingying.digitalhuman.web.dto.SalesBrollGenerateRequest;
import com.lingying.digitalhuman.web.dto.SalesBrollGenerateResult;
import com.lingying.digitalhuman.web.service.SalesBrollService;
import com.lingying.digitalhuman.web.service.SalesBrollVideoComposeService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "销售创作台空镜", description = "口播文案空镜规划与 Seedance2 文生视频（Legacy，请使用 /web/sales/creative/submit）")
@Hidden
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/sales/broll")
public class SalesBrollController {

    @Resource
    private SalesBrollService salesBrollService;

    @Resource
    private SalesBrollVideoComposeService salesBrollVideoComposeService;

    @Operation(summary = "空镜规划并生视频",
            description = "根据口播文案规划空镜时间轴，并按配置调用 Seedance2.0 文生视频生成空镜 mp4")
    @PostMapping("plan-and-generate")
    public R<SalesBrollGenerateResult> planAndGenerate(@RequestBody @Valid SalesBrollGenerateRequest request) {
        return R.ok(salesBrollService.planAndGenerate(request));
    }

    @Operation(summary = "口播视频与空镜合成",
            description = "口播成片与空镜 mp4 均就绪后，按规划帧区间使用 FFmpeg 叠加，返回合成视频 URL")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.COMPOSE_VIDEO_CODE)
    @PostMapping("compose-video")
    public R<SalesBrollComposeResult> composeVideo(@RequestBody @Valid SalesBrollComposeRequest request) {
        return R.ok(salesBrollVideoComposeService.compose(request));
    }
}
