package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.core.entity.TmpUserFeatureLimit;
import com.lingying.digitalhuman.core.vo.TmpFeatureOptionVo;
import com.lingying.digitalhuman.core.vo.TmpFeatureRemainingVo;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitOperations;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitProperties;
import com.lingying.digitalhuman.web.service.ITmpUserFeatureLimitService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 临时功能使用次数限制（用户侧）
 */
@Tag(name = "临时功能限额", description = "查询受限制功能列表及当前登录用户各功能剩余试用次数")
@SaCheckLogin
@RestController
@RequestMapping("/web/tmpUserFeatureLimit")
@Validated
public class TmpUserFeatureLimitController {

    @Resource
    private ITmpUserFeatureLimitService tmpUserFeatureLimitService;

    @Resource
    private TmpFeatureLimitOperations operations;

    @Resource
    private TmpFeatureLimitProperties properties;

    @Operation(summary = "功能选项列表", description = "返回所有受限制功能的 code 与中文 label，供前端下拉或展示使用")
    @PostMapping("featureOptions")
    public R<List<TmpFeatureOptionVo>> featureOptions() {
        List<TmpFeatureOptionVo> options = Arrays.stream(TmpFeatureCodeEnum.values())
                .map(e -> new TmpFeatureOptionVo(e.getCode(), e.getLabel()))
                .collect(Collectors.toList());
        return R.ok(options);
    }

    @Operation(summary = "各功能剩余次数", description = "查询当前登录用户 8 项功能的已用次数、上限与剩余次数；缺失记录时自动补齐")
    @PostMapping("remaining")
    public R<List<TmpFeatureRemainingVo>> remaining() {
        Long userId = SecurityUtils.getUserId();

        for (TmpFeatureCodeEnum feature : TmpFeatureCodeEnum.values()) {
            operations.ensureRecord(userId, feature.getCode());
        }

        List<String> codes = Arrays.stream(TmpFeatureCodeEnum.values())
                .map(TmpFeatureCodeEnum::getCode)
                .collect(Collectors.toList());

        LambdaQueryWrapper<TmpUserFeatureLimit> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TmpUserFeatureLimit::getUserId, userId)
                .in(TmpUserFeatureLimit::getFeatureCode, codes);

        List<TmpUserFeatureLimit> rows = tmpUserFeatureLimitService.list(wrapper);

        Map<String, List<TmpUserFeatureLimit>> grouped = rows.stream()
                .collect(Collectors.groupingBy(TmpUserFeatureLimit::getFeatureCode));

        List<TmpFeatureRemainingVo> result = Arrays.stream(TmpFeatureCodeEnum.values())
                .map(feature -> {
                    List<TmpUserFeatureLimit> list = grouped.getOrDefault(feature.getCode(), List.of());
                    int usedSum = list.stream().map(TmpUserFeatureLimit::getUsedCount)
                            .filter(v -> v != null)
                            .reduce(0, Integer::sum);
                    int maxLimit = list.stream().map(TmpUserFeatureLimit::getMaxLimit)
                            .filter(v -> v != null)
                            .reduce(0, Integer::max);

                    if (maxLimit <= 0) {
                        maxLimit = properties.getDefaultMaxLimit();
                    }

                    int remaining = Math.max(0, maxLimit - usedSum);

                    return new TmpFeatureRemainingVo(
                            feature.getCode(),
                            feature.getLabel(),
                            usedSum,
                            maxLimit,
                            remaining
                    );
                })
                .collect(Collectors.toList());

        return R.ok(result);
    }
}
