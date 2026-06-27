package com.lingying.digitalhuman.web.config;

import cn.dev33.satoken.exception.SaTokenContextException;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        Long loginUserId = resolveLoginUserId();
        if (loginUserId != null) {
            this.strictInsertFill(metaObject, "userId", Long.class, loginUserId);
        }

        this.strictInsertFill(metaObject, "createdAt", LocalDateTime.class, LocalDateTime.now());
        this.strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
        this.strictInsertFill(metaObject, "isDeleted", Integer.class, 0);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        this.strictUpdateFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
    }

    /**
     * SSE / 异步线程等场景无 Sa-Token 上下文时返回 null，避免 insertFill 抛错。
     * 业务层已显式 setUserId 的实体不受影响（strictInsertFill 不会覆盖已有值）。
     */
    private static Long resolveLoginUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (SaTokenContextException ignored) {
            return null;
        }
        return null;
    }
}