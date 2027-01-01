package io.github.ricewines.auth.ldap;

import java.util.Optional;

/// LDAP 目录读写接口：邮箱、用户名、密码均以 OpenLDAP 目录为权威存储（池老师出品）
public interface LdapDirectory {

    /// LDAP 目录是否启用
    boolean isEnabled();

    /// 按用户名（uid）查询目录条目
    Optional<LdapUser> findByUsername(String username);

    /// 按邮箱（mail）查询目录条目
    Optional<LdapUser> findByEmail(String email);

    /// 在目录中新建用户条目（uid + mail + userPassword）
    ///
    /// @param username    登录用户名（目录 uid）
    /// @param email       邮箱，可为空
    /// @param rawPassword 明文密码，内部做 SSHA 摘要后写入 userPassword
    /// @return 新条目的完整 DN
    String createUser(String username, String email, String rawPassword);

    /// 更新已有条目的密码；条目不存在返回 false
    boolean updatePassword(String username, String rawPassword);

    /// 更新已有条目的邮箱（同步补齐 inetOrgPerson 对象类）；条目不存在返回 false
    boolean updateEmail(String username, String email);

    /// 删除条目（本地写入失败时的补偿回滚）；条目不存在返回 false
    boolean deleteUser(String username);
}
