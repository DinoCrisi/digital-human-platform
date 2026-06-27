package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.SysUser;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitOperations;
import com.lingying.digitalhuman.web.service.ISysUserService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 临时用户表（t_sys_user）运维接口：仅 userId==1 可用
 */
@Slf4j
@Tag(name = "运维-临时用户", description = "临时用户表 t_sys_user 的增删改查；仅超级管理员（登录用户 ID=1）可调用")
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/ops/sysUser")
public class SysUserOpsController {

    @Resource
    private ISysUserService sysUserService;

    @Resource
    private TmpFeatureLimitOperations operations;

    private void assertSuperAdmin() {
        Long currentUserId = SecurityUtils.getUserId();
        if (!Objects.equals(currentUserId, 1L)) {
            throw BusinessException.build(ResultCodeEnum.FORBIDDEN);
        }
    }

    @Operation(summary = "创建用户", description = "创建临时用户并自动初始化各功能试用次数记录；返回新用户 ID")
    @PostMapping("create")
    public R<Long> create(@RequestBody @Valid CreateUserRequest req) {
        assertSuperAdmin();

        SysUser user = new SysUser();
        user.setUserCode(req.getUserCode().trim());
        user.setRemark(req.getRemark());
        user.setPoint(req.getPoint() == null ? 0L : req.getPoint());
        user.setPointVersion(0L);
        user.setIsDeleted((byte) 0);
        user.setCreateAt(LocalDateTime.now());

        sysUserService.save(user);

        if (user.getId() != null) {
            for (TmpFeatureCodeEnum feature : TmpFeatureCodeEnum.values()) {
                operations.ensureRecord(user.getId(), feature.getCode());
            }
        }

        log.info("SysUserOps create: userCode={}, id={}", user.getUserCode(), user.getId());
        return R.ok(user.getId());
    }

    @Operation(summary = "更新用户", description = "按 ID 更新备注、点数或软删除标记")
    @PostMapping("update")
    public R<Boolean> update(@RequestBody @Valid UpdateUserRequest req) {
        assertSuperAdmin();

        SysUser user = sysUserService.getById(req.getId());
        if (user == null) {
            throw BusinessException.build(ResultCodeEnum.NOT_FOUND);
        }

        if (req.getRemark() != null) {
            user.setRemark(req.getRemark());
        }
        if (req.getPoint() != null) {
            user.setPoint(req.getPoint());
        }
        if (req.getIsDeleted() != null) {
            user.setIsDeleted(req.getIsDeleted());
        }

        boolean ok = sysUserService.updateById(user);
        log.info("SysUserOps update: id={}, ok={}", req.getId(), ok);
        return R.ok(ok);
    }

    @Operation(summary = "用户详情", description = "根据用户 ID 查询 t_sys_user 记录")
    @PostMapping("detail")
    public R<SysUser> detail(@RequestBody @Valid DetailUserRequest req) {
        assertSuperAdmin();
        SysUser user = sysUserService.getById(req.getId());
        return R.ok(user);
    }

    @Operation(summary = "删除用户", description = "软删除：将 is_deleted 置为 1；超级管理员用户（ID=1）不可删除")
    @PostMapping("delete")
    public R<Boolean> delete(@RequestBody @Valid DeleteUserRequest req) {
        assertSuperAdmin();

        if (Objects.equals(req.getId(), 1L)) {
            throw BusinessException.build(ResultCodeEnum.BAD_REQUEST.getCode(), "超级管理员用户（ID=1）不可删除");
        }

        SysUser user = sysUserService.getById(req.getId());
        if (user == null) {
            throw BusinessException.build(ResultCodeEnum.NOT_FOUND);
        }

        user.setIsDeleted((byte) 1);
        boolean ok = sysUserService.updateById(user);
        log.info("SysUserOps delete: id={}, ok={}", req.getId(), ok);
        return R.ok(ok);
    }

    @Operation(summary = "用户分页列表", description = "分页查询未删除用户；支持按 userCode 精确筛选、按 remark（用户名）模糊筛选，可组合使用")
    @PostMapping("page")
    public R<Page<SysUser>> page(@RequestBody @Valid PageUserRequest req) {
        assertSuperAdmin();

        long pageNo = req.getPageNo() == null ? 1 : req.getPageNo();
        long pageSize = req.getPageSize() == null ? 10 : req.getPageSize();

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> w.eq(SysUser::getIsDeleted, (byte) 0).or().isNull(SysUser::getIsDeleted));
        if (req.getUserCode() != null && !req.getUserCode().isBlank()) {
            wrapper.eq(SysUser::getUserCode, req.getUserCode().trim());
        }
        if (req.getRemark() != null && !req.getRemark().isBlank()) {
            wrapper.like(SysUser::getRemark, req.getRemark().trim());
        }

        Page<SysUser> page = sysUserService.page(new Page<>(pageNo, pageSize), wrapper);
        return R.ok(page);
    }

    @Schema(name = "SysUserOpsCreateUserRequest", description = "创建临时用户请求")
    @Data
    public static class CreateUserRequest {

        @NotBlank(message = "userCode 不能为空")
        @Schema(description = "用户登录码（唯一标识）", example = "demo_user_001", requiredMode = Schema.RequiredMode.REQUIRED)
        private String userCode;

        @Schema(description = "初始点数，默认 0", example = "100")
        private Long point;

        @Schema(description = "用户名/备注（运维展示用，支持模糊查询）")
        private String remark;
    }

    @Schema(name = "SysUserOpsUpdateUserRequest", description = "更新临时用户请求")
    @Data
    public static class UpdateUserRequest {

        @NotNull(message = "id 不能为空")
        @Schema(description = "用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long id;

        @Schema(description = "点数")
        private Long point;

        @Schema(description = "用户名/备注（运维展示用，支持模糊查询）")
        private String remark;

        @Schema(description = "软删除标记：0-正常 1-已删除")
        private Byte isDeleted;
    }

    @Schema(name = "SysUserOpsDetailUserRequest", description = "查询用户详情请求")
    @Data
    public static class DetailUserRequest {

        @NotNull(message = "id 不能为空")
        @Schema(description = "用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long id;
    }

    @Schema(name = "SysUserOpsDeleteUserRequest", description = "删除用户请求")
    @Data
    public static class DeleteUserRequest {

        @NotNull(message = "id 不能为空")
        @Schema(description = "用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
        private Long id;
    }

    @Schema(name = "SysUserOpsPageUserRequest", description = "用户分页查询请求")
    @Data
    public static class PageUserRequest {

        @Schema(description = "页码，从 1 开始，默认 1", example = "1")
        private Long pageNo;

        @Schema(description = "每页条数，默认 10", example = "10")
        private Long pageSize;

        @Schema(description = "按 userCode 精确筛选，可选")
        private String userCode;

        @Schema(description = "按 remark（用户名）模糊筛选，可选", example = "张三")
        private String remark;
    }
}
