package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// 验证码登录请求
@Data
public class LoginRequest {

    /// 接入系统标识
    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    /// 验证码场景：EMAIL / PHONE
    @NotBlank(message = "scene 不能为空")
    private String scene;

    /// 接收目标：邮箱地址或手机号
    @NotBlank(message = "target 不能为空")
    private String target;

    /// 验证码
    @NotBlank(message = "code 不能为空")
    private String code;
}
