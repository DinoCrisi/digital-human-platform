package com.lingying.digitalhuman.web.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.SysUser;
import com.lingying.digitalhuman.core.vo.LoginVo;
import com.lingying.digitalhuman.web.mapper.SysUserMapper;
import com.lingying.digitalhuman.web.service.ISysUserService;
import com.lingying.digitalhuman.web.service.IAssetTrainingFolderService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 用户表（临时使用） 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-21
 */
@Service
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements ISysUserService {

    @Resource
    private IAssetTrainingFolderService assetTrainingFolderService;

    @Override
    public LoginVo loginByUid(String uid) {
        String userCode = uid == null ? null : uid.trim();
        SysUser user = this.getOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserCode, userCode)
                .and(w -> w.eq(SysUser::getIsDeleted, (byte) 0).or().isNull(SysUser::getIsDeleted))
                .last("LIMIT 1"));
        if (user == null || user.getId() == null) {
            throw BusinessException.build(ResultCodeEnum.BAD_REQUEST.getCode(), "无效的 uid");
        }

        // 使用 sa-token 全局 timeout（application.yml，默认 30 天），勿在此处 setTimeout(-1) 覆盖为永久有效
        StpUtil.login(user.getId());

        // 确保当前用户训练素材库下存在默认文件夹（不存在则创建）
        assetTrainingFolderService.getOrCreateDefaultFolderId(user.getId());

        LoginVo vo = new LoginVo();
        vo.setUid(userCode);
        vo.setToken(StpUtil.getTokenValue());
        return vo;
    }
}
