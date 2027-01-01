package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// 邮箱验证码注册请求：可选同时设置登录用户名与密码（池老师出品）
@Data
public class EmailRegisterRequest {

    /// 接入系统标识
    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    /// 注册邮箱
    @NotBlank(message = "email 不能为空")
    @Email(message = "email 格式不正确")
    private String email;

    /// 邮箱验证码
    @NotBlank(message = "code 不能为空")
    private String code;

    /// 可选登录用户名：填写 password 时必填（3-32 位字母、数字、下划线、点、短横线）
    private String username;

    /// 可选登录密码：填写后可直接用邮箱或用户名 + 密码登录（8-64 位）
    private String password;
}
