package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitBypassTokenService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "销售创作台限额豁免", description = "Legacy 分步流程 bypass token（一体化任务请使用 /web/sales/creative/submit）")
@Hidden
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/sales/creative")
public class SalesCreativeBypassTokenController {

    private final TmpFeatureLimitBypassTokenService bypassTokenService;

    public SalesCreativeBypassTokenController(TmpFeatureLimitBypassTokenService bypassTokenService) {
        this.bypassTokenService = bypassTokenService;
    }

    @Operation(summary = "签发销售创作台 bypass token",
            description = "Legacy：分步调用 imgGenDH/genVideo 时使用；一体化任务无需此接口")
    @PostMapping("bypass-token")
    public R<Map<String, Object>> issueBypassToken(
            @RequestParam(name = "ttlSeconds", required = false, defaultValue = "300")
            @Min(value = 1, message = "ttlSeconds 最小为 1")
            @Max(value = 1800, message = "ttlSeconds 最大为 1800")
            int ttlSeconds
    ) {
        long userId = SecurityUtils.getUserId();
        String token = bypassTokenService.issueToken(
                userId,
                TmpFeatureLimitBypassTokenService.DEFAULT_PURPOSE,
                ttlSeconds
        );
        TmpFeatureLimitBypassTokenService.VerifiedPayload payload = bypassTokenService.verifyToken(token);
        long exp = payload != null ? payload.expMs : 0L;
        return R.ok(Map.of(
                "token", token,
                "headerName", TmpFeatureLimitBypassTokenService.HEADER_TOKEN,
                "expireAtMs", exp
        ));
    }
}
