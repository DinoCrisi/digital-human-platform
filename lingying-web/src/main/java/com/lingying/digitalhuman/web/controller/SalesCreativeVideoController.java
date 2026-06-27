package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.core.dto.SalesCreativeVideoSubmitDto;
import com.lingying.digitalhuman.tmpfeaturelimit.ConsumeMode;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimit;
import com.lingying.digitalhuman.web.service.ISalesCreativeVideoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "销售创作台", description = "空镜 + 图生数字人 + 口播 + 合成一体化任务")
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/sales/creative")
public class SalesCreativeVideoController {

    @Resource
    private ISalesCreativeVideoService salesCreativeVideoService;

    @Operation(summary = "提交销售创作一体化视频任务",
            description = "一次提交完成空镜规划、图生数字人、口播合成与 FFmpeg 插空镜；结果写入 t_video_project，通过 SSE video_gen_result 通知")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.COMPOSE_VIDEO_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("submit")
    public R<String> submit(@RequestBody @Valid SalesCreativeVideoSubmitDto dto) {
        return R.ok(salesCreativeVideoService.submit(dto));
    }
}
