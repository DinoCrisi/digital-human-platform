package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.TmpUserFeatureLimit;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitOperations;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitProperties;
import com.lingying.digitalhuman.web.service.ITmpUserFeatureLimitService;
import com.lingying.digitalhuman.web.tmpfeaturelimit.TmpFeatureLimitBootstrap;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 临时功能使用次数限制 - 运维接口
 */
@Slf4j
@Tag(name = "运维-临时功能限额", description = "调整用户各 AI 功能试用次数上限与已用次数；写接口仅超级管理员（登录用户 ID=1）可调用，查询接口允许登录用户访问")
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/ops/tmpFeatureLimit")
public class TmpFeatureLimitOpsController {

    @Resource
    private ITmpUserFeatureLimitService tmpUserFeatureLimitService;

    @Resource
    private TmpFeatureLimitOperations operations;

    @Resource
    private TmpFeatureLimitProperties properties;

    @Resource
    private TmpFeatureLimitBootstrap bootstrap;

    /**
     * 仅对“写接口”（增删改等影响额度/用量的操作）做超级管理员限制。
     * 查询接口允许登录用户访问，用于运维页或用户侧展示。
     */
    private void assertSuperAdminForWrite() {
        Long currentUserId = SecurityUtils.getUserId();
        if (!Objects.equals(currentUserId, 1L)) {
            throw BusinessException.build(ResultCodeEnum.FORBIDDEN);
        }
    }

    @Operation(summary = "增加可用次数", description = "在现有 max_limit 基础上增加配额；featureCode 为空时对全部 8 项功能生效")
    @PostMapping("grant")
    public R<Boolean> grant(@RequestBody @Valid GrantRequest req) {
        assertSuperAdminForWrite();

        if (req.getUserId() == null || req.getAddQuota() == null) {
            return R.fail(ResultCodeEnum.BAD_REQUEST);
        }

        List<String> featureCodes = resolveFeatureCodes(req.getFeatureCode());
        for (String featureCode : featureCodes) {
            operations.ensureRecord(req.getUserId(), featureCode);

            List<TmpUserFeatureLimit> rows = tmpUserFeatureLimitService.list(
                    new LambdaQueryWrapper<TmpUserFeatureLimit>()
                            .eq(TmpUserFeatureLimit::getUserId, req.getUserId())
                            .eq(TmpUserFeatureLimit::getFeatureCode, featureCode)
            );

            if (rows == null || rows.isEmpty()) {
                TmpUserFeatureLimit row = new TmpUserFeatureLimit();
                row.setUserId(req.getUserId());
                row.setFeatureCode(featureCode);
                row.setUsedCount(0);
                row.setMaxLimit(properties.getDefaultMaxLimit());
                row.setCreateTime(LocalDateTime.now());
                row.setUpdateTime(LocalDateTime.now());
                tmpUserFeatureLimitService.save(row);
                rows = List.of(row);
            }

            for (TmpUserFeatureLimit row : rows) {
                Integer oldMax = row.getMaxLimit() == null ? properties.getDefaultMaxLimit() : row.getMaxLimit();
                int newMax = oldMax + req.getAddQuota();
                newMax = Math.max(0, newMax);

                row.setMaxLimit(newMax);
                row.setUpdateTime(LocalDateTime.now());
                tmpUserFeatureLimitService.updateById(row);
            }
        }

        log.info("TmpFeatureLimitOps grant: targetUserId={}, featureCode={}, addQuota={}",
                req.getUserId(), req.getFeatureCode(), req.getAddQuota());
        return R.ok(true);
    }

    @Operation(summary = "设置上限", description = "将 max_limit 设为指定值；featureCode 为空时对全部功能生效")
    @PostMapping("setMax")
    public R<Boolean> setMax(@RequestBody @Valid SetMaxRequest req) {
        assertSuperAdminForWrite();

        if (req.getUserId() == null || req.getMaxLimit() == null) {
            return R.fail(ResultCodeEnum.BAD_REQUEST);
        }

        List<String> featureCodes = resolveFeatureCodes(req.getFeatureCode());
        for (String featureCode : featureCodes) {
            operations.ensureRecord(req.getUserId(), featureCode);

            List<TmpUserFeatureLimit> rows = tmpUserFeatureLimitService.list(
                    new LambdaQueryWrapper<TmpUserFeatureLimit>()
                            .eq(TmpUserFeatureLimit::getUserId, req.getUserId())
                            .eq(TmpUserFeatureLimit::getFeatureCode, featureCode)
            );
            if (rows == null || rows.isEmpty()) {
                continue;
            }

            for (TmpUserFeatureLimit row : rows) {
                row.setMaxLimit(Math.max(0, req.getMaxLimit()));
                row.setUpdateTime(LocalDateTime.now());
                tmpUserFeatureLimitService.updateById(row);
            }
        }

        log.info("TmpFeatureLimitOps setMax: targetUserId={}, featureCode={}, maxLimit={}",
                req.getUserId(), req.getFeatureCode(), req.getMaxLimit());
        return R.ok(true);
    }

    @Operation(summary = "重置已用次数", description = "将 used_count 置为 0；featureCode 为空时对全部功能生效")
    @PostMapping("resetUsed")
    public R<Boolean> resetUsed(@RequestBody @Valid ResetUsedRequest req) {
        assertSuperAdminForWrite();

        if (req.getUserId() == null) {
            return R.fail(ResultCodeEnum.BAD_REQUEST);
        }

        List<String> featureCodes = resolveFeatureCodes(req.getFeatureCode());
        for (String featureCode : featureCodes) {
            operations.ensureRecord(req.getUserId(), featureCode);
            List<TmpUserFeatureLimit> rows = tmpUserFeatureLimitService.list(
                    new LambdaQueryWrapper<TmpUserFeatureLimit>()
                            .eq(TmpUserFeatureLimit::getUserId, req.getUserId())
                            .eq(TmpUserFeatureLimit::getFeatureCode, featureCode)
            );
            for (TmpUserFeatureLimit row : rows) {
                row.setUsedCount(0);
                row.setUpdateTime(LocalDateTime.now());
                tmpUserFeatureLimitService.updateById(row);
            }
        }

        log.info("TmpFeatureLimitOps resetUsed: targetUserId={}, featureCode={}",
                req.getUserId(), req.getFeatureCode());
        return R.ok(true);
    }

    @Operation(summary = "初始化用户限额", description = "将 used_count 置 0、max_limit 恢复为系统默认值；featureCode 为空时对全部功能生效")
    @PostMapping("initUser")
    public R<Boolean> initUser(@RequestBody @Valid InitUserRequest req) {
        assertSuperAdminForWrite();

        if (req.getUserId() == null) {
            return R.fail(ResultCodeEnum.BAD_REQUEST);
        }

        List<String> featureCodes = resolveFeatureCodes(req.getFeatureCode());
        for (String featureCode : featureCodes) {
            operations.ensureRecord(req.getUserId(), featureCode);

            List<TmpUserFeatureLimit> rows = tmpUserFeatureLimitService.list(
                    new LambdaQueryWrapper<TmpUserFeatureLimit>()
                            .eq(TmpUserFeatureLimit::getUserId, req.getUserId())
                            .eq(TmpUserFeatureLimit::getFeatureCode, featureCode)
            );
            if (rows == null || rows.isEmpty()) {
                continue;
            }

            for (TmpUserFeatureLimit row : rows) {
                row.setUsedCount(0);
                row.setMaxLimit(properties.getDefaultMaxLimit());
                row.setUpdateTime(LocalDateTime.now());
                tmpUserFeatureLimitService.updateById(row);
            }
        }

        log.info("TmpFeatureLimitOps initUser: targetUserId={}, featureCode={}",
                req.getUserId(), req.getFeatureCode());
        return R.ok(true);
    }

    @Operation(summary = "全量用户补齐限额记录", description = "遍历所有未删除用户，为每项功能 ensure 限额记录（幂等，可重复执行）")
    @PostMapping("bootstrapAll")
    public R<Boolean> bootstrapAll() {
        assertSuperAdminForWrite();
        bootstrap.bootstrapAllUsers();
        return R.ok(true);
    }

    @Operation(summary = "查询用户限额明细", description = "返回指定用户在 t_tmp_user_feature_limit 中的原始行数据，可按 featureCode 筛选；该接口为查询接口，允许登录用户访问")
    @PostMapping("listByUser")
    public R<List<TmpUserFeatureLimit>> listByUser(@RequestBody @Valid ListByUserRequest req) {
        LambdaQueryWrapper<TmpUserFeatureLimit> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TmpUserFeatureLimit::getUserId, req.getUserId());
        if (req.getFeatureCode() != null && !req.getFeatureCode().isBlank()) {
            wrapper.eq(TmpUserFeatureLimit::getFeatureCode, req.getFeatureCode());
        }

        return R.ok(tmpUserFeatureLimitService.list(wrapper));
    }

    private List<String> resolveFeatureCodes(String featureCode) {
        if (featureCode == null || featureCode.isBlank()) {
            return Arrays.stream(TmpFeatureCodeEnum.values())
                    .map(TmpFeatureCodeEnum::getCode)
                    .toList();
        }
        return List.of(featureCode);
    }

    @Schema(name = "TmpFeatureLimitOpsGrantRequest", description = "增加功能可用次数请求")
    @Data
    public static class GrantRequest {

        @NotNull
        @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long userId;

        @Schema(description = "功能编码（TmpFeatureCodeEnum.code）；为空表示全部 8 项功能", example = "TEXT_GEN_DH")
        private String featureCode;

        @NotNull
        @Schema(description = "增加的配额（在现有 max_limit 上累加）", example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
        private Integer addQuota;
    }

    @Schema(name = "TmpFeatureLimitOpsSetMaxRequest", description = "设置功能次数上限请求")
    @Data
    public static class SetMaxRequest {

        @NotNull
        @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long userId;

        @Schema(description = "功能编码；为空表示全部功能", example = "GEN_VIDEO_FAST")
        private String featureCode;

        @NotNull
        @Schema(description = "新的 max_limit 上限", example = "10", requiredMode = Schema.RequiredMode.REQUIRED)
        private Integer maxLimit;
    }

    @Schema(name = "TmpFeatureLimitOpsResetUsedRequest", description = "重置已用次数请求")
    @Data
    public static class ResetUsedRequest {

        @NotNull
        @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long userId;

        @Schema(description = "功能编码；为空表示全部功能", example = "COPYWRITING")
        private String featureCode;
    }

    @Schema(name = "TmpFeatureLimitOpsInitUserRequest", description = "初始化用户功能限额请求")
    @Data
    public static class InitUserRequest {

        @NotNull
        @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long userId;

        @Schema(description = "功能编码；为空表示全部功能", example = "IMG_GEN_DH")
        private String featureCode;
    }

    @Schema(name = "TmpFeatureLimitOpsListByUserRequest", description = "查询用户限额明细请求")
    @Data
    public static class ListByUserRequest {

        @NotNull
        @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long userId;

        @Schema(description = "功能编码，可选；不传则返回该用户全部限额行", example = "VIDEO_GEN_DH")
        private String featureCode;
    }
}
