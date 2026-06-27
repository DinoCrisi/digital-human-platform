package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.core.dto.LoginDto;
import com.lingying.digitalhuman.core.vo.LoginVo;
import com.lingying.digitalhuman.web.service.ISysUserService;
import com.lingying.digitalhuman.web.service.IAssetTrainingFolderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录相关
 *
 * @since: 2026/4/29
 */
@Tag(name = "认证管理", description = "负责用户登录、注销及权限校验")
@Validated
@RestController
@RequestMapping("/auth")
public class LoginController {

    @Resource
    private ISysUserService sysUserService;

    @Resource
    private IAssetTrainingFolderService assetTrainingFolderService;

    /**
     * 临时登录接口
     */
    @Operation(summary = "临时登录接口", description = "开发调试使用的快速登录入口（默认ID为1）")
    @PostMapping("login")
    public void login() {
        long userId = 1L;
        StpUtil.login(userId);
        // 同样确保默认训练文件夹已创建（调试账号也需要）
        assetTrainingFolderService.getOrCreateDefaultFolderId(userId);
    }

    /**
     * uid 登录：前端传入 uid，按 t_sys_user.user_code 查用户后建立 Sa-Token 会话。
     */
    @Operation(summary = "uid 登录", description = "根据前端 uid（对应 user_code）查询用户并签发 Token")
    @PostMapping("code")
    public R<LoginVo> loginByCode(@Valid @RequestBody LoginDto loginDto) {
        return R.ok(sysUserService.loginByUid(loginDto.getUid()));
    }

    /**
     * 注销登录
     */
    @Operation(summary = "注销登录")
    @PostMapping("logout")
    public void logout() {
        StpUtil.logout();
    }

}