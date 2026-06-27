package com.lingying.digitalhuman.common.exception;

import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import lombok.Getter;

/**
 * 自定义业务异常
 * 用于在业务逻辑处理中主动抛出已知业务错误
 */
@Getter
public class BusinessException extends RuntimeException {

    private final Integer code;

    // 1. 将构造方法私有化，防止外部使用 new 关键字创建
    private BusinessException(String message) {
        super(message);
        this.code = ResultCodeEnum.ERROR.getCode();
    }

    private BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    private BusinessException(ResultCodeEnum resultCodeEnum) {
        super(resultCodeEnum.getMessage());
        this.code = resultCodeEnum.getCode();
    }

    // ================== 2. 暴露静态工厂方法 ==================

    /**
     * 默认错误码，自定义错误信息
     */
    public static BusinessException build(String message) {
        return new BusinessException(message);
    }

    /**
     * 自定义错误码和错误信息
     */
    public static BusinessException build(Integer code, String message) {
        return new BusinessException(code, message);
    }

    /**
     * 通过结果枚举快速构建
     */
    public static BusinessException build(ResultCodeEnum resultCodeEnum) {
        return new BusinessException(resultCodeEnum);
    }

    // 如果你更喜欢用 error 作为语义化名称，也可以加上这个：
    public static BusinessException error(String message) {
        return new BusinessException(message);
    }
}