package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前登录用户信息（用于前端权限展示）
 */
@Tag(name = "当前用户", description = "用于前端获取当前登录用户信息（如 userId），决定是否显示运维/管理菜单")
@Validated
@SaCheckLogin
@RestController
@RequestMapping("/web/currentUser")
public class CurrentUserController {

    @Operation(summary = "获取当前用户ID", description = "返回当前登录用户 userId；用于前端判断是否展示管理菜单（如 userId==1 显示运维入口）")
    @PostMapping("id")
    public R<Long> currentUserId() {
        return R.ok(SecurityUtils.getUserId());
    }
}

