package io.github.ricewines.auth.ldap;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/// LDAP 目录用户条目（池老师出品）
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LdapUser {

    /// 条目完整 DN
    private String dn;
    /// 用户名（目录 uid）
    private String username;
    /// 邮箱（目录 mail，可为空）
    private String email;
}
