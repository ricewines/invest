package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// 账号密码注册请求：可选同时设置邮箱（邮箱必须通过验证码验证）（池老师出品）
@Data
public class PasswordRegisterRequest {

    /// 接入系统标识
    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    /// 登录用户名（3-32 位字母/数字/下划线/点/短横线）
    @NotBlank(message = "username 不能为空")
    private String username;

    /// 登录密码（8-64 位）
    @NotBlank(message = "password 不能为空")
    private String password;

    /// 可选邮箱：填写后需同时提供 emailCode 完成邮箱验证
    @Email(message = "email 格式不正确")
    private String email;

    /// 邮箱验证码（设置邮箱时必填）
    private String emailCode;
}
