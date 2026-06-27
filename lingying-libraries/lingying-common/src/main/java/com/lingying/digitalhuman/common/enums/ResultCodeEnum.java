package com.lingying.digitalhuman.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 全局通用及业务异常状态码枚举
 * 规范：
 * 200: 成功
 * 4xx: 客户端请求错误或业务校验不通过
 * 5xx: 服务端系统内部错误
 * 业务错误码建议按模块划分号段，例如：资产模块 41xx，创作模块 42xx，计费模块 43xx
 */
@Getter
@AllArgsConstructor
public enum ResultCodeEnum {

    SUCCESS(200, "操作成功"),
    ERROR(500, "系统内部异常，请联系管理员"),

    // 标准请求错误
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期，请重新登录"),
    TOKEN_INVALID(401, "Token 无效或已过期"),
    TOKEN_MISSING(401, "请求未携带 Token"),
    FORBIDDEN(403, "无权限访问该资源"),
    NOT_PERMISSION(403, "权限不足，拒绝访问"),
    NOT_ROLE(403, "角色权限不足，拒绝访问"),
    NOT_FOUND(404, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),

    // 数字人业务特定错误码 (示例号段)
    REPEATED_SUBMIT(4001, "请勿重复提交请求"),
    DUPLICATE_KEY_ERROR(4002, "数据记录已存在，请勿重复添加"),
    DATABASE_ERROR(5001, "数据库执行异常，请联系管理员"),
    ACCOUNT_DISABLED(4012, "账号已被封禁，请联系管理员"),
    POINTS_INSUFFICIENT(4301, "点数不足，请充值"),
    PORTRAIT_AUTH_FAILED(4101, "授权视频未通过验证，请重新录制"),
    FILE_FORMAT_UNSUPPORTED(4102, "不支持的文件格式，请重新上传"),
    FILE_SIZE_EXCEEDED(4103, "文件大小超出限制"),
    ASSET_GENERATING(4201, "资产正在生成中，请耐心等待"),
    DRAFT_CONTENT_EMPTY(4202, "文案不可为空，无法保存草稿"),

    // 临时功能使用次数限制（4310 起）
    FEATURE_LIMIT_EXCEEDED(4310, "该功能试用次数已用完");

    private final Integer code;
    private final String message;
}