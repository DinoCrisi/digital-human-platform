package com.lingying.digitalhuman.web.tmpfeaturelimit;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitOperations;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitProperties;
import com.lingying.digitalhuman.core.entity.SysUser;
import com.lingying.digitalhuman.web.service.ISysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class TmpFeatureLimitBootstrap {

    private final ISysUserService sysUserService;
    private final TmpFeatureLimitOperations operations;
    private final TmpFeatureLimitProperties properties;

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        bootstrapAllUsers();
    }

    /**
     * 手动触发：为所有用户补齐 missing 的 t_tmp_user_feature_limit 记录。
     * 临时系统不做复杂分布式锁：低并发场景下通常可接受。
     */
    public void bootstrapAllUsers() {
        if (!properties.isEnabled()) {
            return;
        }

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> w.eq(SysUser::getIsDeleted, (byte) 0).or().isNull(SysUser::getIsDeleted));

        int pageSize = 500;
        long total = sysUserService.count(wrapper);

        long current = 1;
        long processedUsers = 0;
        while (processedUsers < total) {
            Page<SysUser> page = new Page<>(current, pageSize);
            sysUserService.page(page, wrapper);
            if (page.getRecords() == null || page.getRecords().isEmpty()) {
                break;
            }
            for (SysUser user : page.getRecords()) {
                if (user == null || user.getId() == null) {
                    continue;
                }
                for (TmpFeatureCodeEnum feature : TmpFeatureCodeEnum.values()) {
                    operations.ensureRecord(user.getId(), feature.getCode());
                }
            }
            processedUsers += page.getRecords().size();
            current++;
        }

        log.info("TmpFeatureLimitBootstrap finished: totalUsers={}, processedUsers={}", total, processedUsers);
    }
}

