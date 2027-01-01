package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// 账号密码登录请求（池老师出品）
@Data
public class PasswordLoginRequest {

    /// 接入系统标识
    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    /// 登录账号：用户名或已绑定邮箱
    @NotBlank(message = "account 不能为空")
    private String account;

    /// 登录密码
    @NotBlank(message = "password 不能为空")
    private String password;
}
