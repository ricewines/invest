package io.github.ricewines.auth.ldap;

import java.util.Optional;

/// LDAP 认证器抽象：屏蔽底层目录协议差异，便于单元测试替换与后续切换实现（池老师出品）
public interface LdapAuthenticator {

    /// LDAP 认证是否启用
    boolean isEnabled();

    /// 使用用户名 + 密码向 LDAP 发起绑定认证
    ///
    /// @param username 登录用户名（对应目录 uid）
    /// @param password 明文密码
    /// @return 认证成功返回用户完整 DN；认证失败返回空
    Optional<String> authenticate(String username, String password);

    /// 将用户名按配置模板渲染为完整 DN（便于排查与日志）
    ///
    /// @param username 登录用户名
    /// @return 完整 DN
    String resolveDn(String username);
}
