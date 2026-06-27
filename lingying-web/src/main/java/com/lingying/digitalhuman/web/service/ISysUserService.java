package com.lingying.digitalhuman.web.service;

import com.lingying.digitalhuman.core.entity.SysUser;
import com.lingying.digitalhuman.core.vo.LoginVo;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 用户表（临时使用） 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-21
 */
public interface ISysUserService extends IService<SysUser> {

    /**
     * 根据前端 uid（对应 user_code）查询用户并执行 Sa-Token 登录。
     */
    LoginVo loginByUid(String uid);
}
