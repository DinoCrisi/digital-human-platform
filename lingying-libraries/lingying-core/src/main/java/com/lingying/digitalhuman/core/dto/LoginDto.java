package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

/**
 * 登录请求
 */
@Getter
@Setter
@ToString
@Schema(name = "LoginDto", description = "登录请求")
public class LoginDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "uid 不能为空")
    @Schema(description = "前端 URL 参数 uid（字符串登录凭证）", example = "a8f3c2e1-9b4d-4f6a-bc12-8d0e5f7a9c3b", requiredMode = Schema.RequiredMode.REQUIRED)
    private String uid;
}
