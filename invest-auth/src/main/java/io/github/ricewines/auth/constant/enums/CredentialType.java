package io.github.ricewines.auth.constant.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/// 账号凭据类型：区分本地账号密码与 LDAP 目录账号（池老师出品）
@Getter
@AllArgsConstructor
public enum CredentialType {
    /// 本地账号密码：密码以 BCrypt 哈希存储
    PASSWORD("PASSWORD", "账号密码"),
    /// LDAP 目录账号：密码校验委托 OpenLDAP，本地不存密码
    LDAP("LDAP", "LDAP 认证"),
    ;

    /// 写入数据库的编码
    private final String code;
    /// 中文展示名称
    private final String label;
}
