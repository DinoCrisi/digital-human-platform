package com.lingying.digitalhuman.web.config;


import cn.dev33.satoken.exception.*;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.common.exception.IdempotentException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.util.stream.Collectors;

/**
 * 全局统一异常拦截处理器
 * 拦截 Controller 层抛出的各类异常，并包装为统一的 JSON 格式返回给前端
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 拦截自定义的业务异常
     */
    @ExceptionHandler(BusinessException.class)
    public R<?> handleBusinessException(BusinessException e, HttpServletRequest request) {
        log.warn("业务异常拦截: URI: {}, Code: {}, Message: {}", request.getRequestURI(), e.getCode(), e.getMessage());
        return R.fail(e.getCode(), e.getMessage());
    }

    /**
     * 拦截自定义的业务异常
     */
    @ExceptionHandler(IdempotentException.class)
    public R<?> handleIdempotentException(IdempotentException e, HttpServletRequest request) {
        log.warn("业务异常拦截: URI: {}, Code: {}, Message: {}", request.getRequestURI(), ResultCodeEnum.REPEATED_SUBMIT.getCode(), e.getMessage());
        return R.fail(ResultCodeEnum.REPEATED_SUBMIT.getCode(), e.getMessage());
    }

    /**
     * 拦截 Spring MVC 参数校验异常 (针对 @RequestBody 参数绑定)
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<?> handleMethodArgumentNotValidException(MethodArgumentNotValidException e, HttpServletRequest request) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        log.warn("参数校验异常拦截: URI: {}, Message: {}", request.getRequestURI(), message);
        return R.fail(ResultCodeEnum.BAD_REQUEST.getCode(), message);
    }

    /**
     * 拦截 Spring MVC 表单参数校验异常 (针对表单提交)
     */
    @ExceptionHandler(BindException.class)
    public R<?> handleBindException(BindException e, HttpServletRequest request) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        log.warn("参数绑定异常拦截: URI: {}, Message: {}", request.getRequestURI(), message);
        return R.fail(ResultCodeEnum.BAD_REQUEST.getCode(), message);
    }

    /**
     * 兜底拦截不可预知的系统异常
     * 避免直接将服务端内部错误堆栈暴露给前端
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public R<?> handleNoResourceFoundException(NoResourceFoundException e, HttpServletRequest request) {
        if (e.getMessage().contains("/lingying/favicon.ico")) {
            return R.fail();
        }
        log.error("系统未知异常拦截: URI: {}", request.getRequestURI(), e);
        return R.fail(ResultCodeEnum.ERROR);
    }

    /**
     * 兜底拦截不可预知的系统异常
     * 避免直接将服务端内部错误堆栈暴露给前端
     */
    // 确保整个类里只有一个 @ExceptionHandler(Exception.class)
    @ExceptionHandler(Exception.class)
    public Object handleException(HttpServletRequest request, Exception e) {
        // 1. 构建你原有的统一异常对象 R
        R errorResult = R.fail(e.getMessage() != null ? e.getMessage() : "系统异常");

        // 2. 检查是否是 SSE 流式请求
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE)) {
            // 【关键修复】如果是 SSE，手动转成 JSON 字符串，并拼接 "data: \n\n" 格式
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.TEXT_EVENT_STREAM);
            String sseFormatError = "data: " + JSON.toJSONString(errorResult) + "\n\n";
            return new ResponseEntity<>(sseFormatError, headers, HttpStatus.OK);
        }

        // 3. 普通的 JSON 请求，直接返回 R 对象
        return errorResult;
    }

    /**
     * 拦截 Sa-Token 无权访问异常
     */
    @ExceptionHandler(NotPermissionException.class)
    public R<?> handleNotPermissionException(NotPermissionException e, HttpServletRequest request) {
        log.warn("权限校验失败: URI: {}, Permission: {}", request.getRequestURI(), e.getPermission());
        return R.fail(ResultCodeEnum.FORBIDDEN.getCode(), "缺少权限：" + e.getPermission());
    }

    /**
     * 拦截 Sa-Token 角色异常
     */
    @ExceptionHandler(NotRoleException.class)
    public R<?> handleNotRoleException(NotRoleException e, HttpServletRequest request) {
        log.warn("角色校验失败: URI: {}, Role: {}", request.getRequestURI(), e.getRole());
        return R.fail(ResultCodeEnum.FORBIDDEN.getCode(), "缺少角色：" + e.getRole());
    }

    /**
     * 拦截 Sa-Token 未登录异常
     */
    @ExceptionHandler(NotLoginException.class)
    public R<?> handleNotLoginException(NotLoginException e, HttpServletRequest request) {
        // 细分未登录的类型
        String message;
        if (e.getType().equals(NotLoginException.NOT_TOKEN)) {
            message = "未登录";
        } else if (e.getType().equals(NotLoginException.INVALID_TOKEN)) {
            message = "Token 无效";
        } else if (e.getType().equals(NotLoginException.TOKEN_TIMEOUT)) {
            message = "登录已过期，请重新登录";
        } else if (e.getType().equals(NotLoginException.BE_REPLACED)) {
            message = "您的账号已在其他地方登录，您已被迫下线";
        } else if (e.getType().equals(NotLoginException.KICK_OUT)) {
            message = "您已被管理员强制下线";
        } else {
            message = "当前会话未登录";
        }
        log.warn("登录校验失败: URI: {}, Type: {}, Message: {}", request.getRequestURI(), e.getType(), message);
        return R.fail(ResultCodeEnum.UNAUTHORIZED.getCode(), message);
    }

    /**
     * 拦截 Sa-Token 账号封禁异常
     */
    @ExceptionHandler(DisableServiceException.class)
    public R<?> handleDisableServiceException(DisableServiceException e, HttpServletRequest request) {
        log.warn("账号封禁拦截: URI: {}, 服务类型: {}, 封禁剩余时间: {}秒",
                request.getRequestURI(), e.getService(), e.getDisableTime());
        return R.fail(ResultCodeEnum.ACCOUNT_DISABLED.getCode(),
                "账号已被封禁，解封剩余时间：" + e.getDisableTime() + "秒");
    }

    /**
     * 拦截 Sa-Token 其他异常（兜底）
     */
    @ExceptionHandler(SaTokenException.class)
    public R<?> handleSaTokenException(SaTokenException e, HttpServletRequest request) {
        log.error("Sa-Token 内部逻辑异常: URI: {}", request.getRequestURI(), e);
        return R.fail(ResultCodeEnum.FORBIDDEN.getCode(), e.getMessage());
    }

    /**
     * 拦截数据库唯一键重复异常 (DuplicateKeyException)
     * 通常由违反数据库表的 UNIQUE 约束引起
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public R<?> handleDuplicateKeyException(DuplicateKeyException e, HttpServletRequest request) {
        log.warn("数据库唯一键冲突: URI: {}, Message: {}", request.getRequestURI(), e.getMessage());
        return R.fail(ResultCodeEnum.DUPLICATE_KEY_ERROR.getCode(), ResultCodeEnum.DUPLICATE_KEY_ERROR.getMessage());
    }

    /**
     * 拦截其他底层数据库和 SQL 异常
     * 防止将 SQL 语法错误或表结构直接暴露给前端
     */
    @ExceptionHandler({SQLException.class, DataAccessException.class})
    public R<?> handleDatabaseException(Exception e, HttpServletRequest request) {
        log.error("数据库内部执行异常: URI: {}", request.getRequestURI(), e);
        return R.fail(ResultCodeEnum.DATABASE_ERROR.getCode(), ResultCodeEnum.DATABASE_ERROR.getMessage());
    }


}