package com.lingying.digitalhuman.web.config;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.stp.StpInterface;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;
import java.util.List;

/**
 * Sa-Token 补充配置：登录态优先写入 Cookie，便于前端「只登录一次、后续 URL 无 uid 仍可访问」。
 */
@Configuration
public class SaTokenConfig {

    /**
     * 当前为临时 uid 登录，无角色权限体系；预留扩展点。
     */
    @Bean
    public StpInterface stpInterface() {
        return new StpInterface() {
            @Override
            public List<String> getPermissionList(Object loginId, String loginType) {
                return Collections.emptyList();
            }

            @Override
            public List<String> getRoleList(Object loginId, String loginType) {
                return Collections.emptyList();
            }
        };
    }
}
