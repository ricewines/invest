package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// 设置 / 修改账号密码请求（池老师出品）
///
/// 适用于邮箱验证码注册（或邮箱验证码登录）后尚未设置密码的用户，以及 LDAP 用户追加本地密码。
/// 身份由 Authorization 请求头中的访问令牌确定。
@Data
public class SetPasswordRequest {

    /// 登录用户名：用户尚无凭据时必填；已有凭据时可留空（表示沿用原用户名），填写则更新用户名
    private String username;

    /// 登录密码（8-64 位）
    @NotBlank(message = "password 不能为空")
    private String password;
}
