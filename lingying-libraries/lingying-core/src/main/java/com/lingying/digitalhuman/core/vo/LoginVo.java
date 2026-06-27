package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

/**
 * 登录响应
 */
@Getter
@Setter
@ToString
@Schema(name = "LoginVo", description = "登录响应")
public class LoginVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "登录 uid")
    private String uid;

    @Schema(description = "访问令牌（永久有效）")
    private String token;
}
