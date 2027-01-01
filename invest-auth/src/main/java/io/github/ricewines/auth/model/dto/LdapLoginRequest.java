package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// LDAP（OpenLDAP）登录请求（池老师出品）
@Data
public class LdapLoginRequest {

    /// 接入系统标识
    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    /// LDAP 用户名（目录 uid）
    @NotBlank(message = "username 不能为空")
    private String username;

    /// LDAP 密码
    @NotBlank(message = "password 不能为空")
    private String password;
}
