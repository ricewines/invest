package io.github.ricewines.auth;

import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.ldap.OpenLdapAuthenticator;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// OpenLDAP 认证器单元测试：覆盖开关、空密码防护与 DN 模板渲染（池老师出品）
class OpenLdapAuthenticatorTest {

    /// 构造认证器
    private OpenLdapAuthenticator build(boolean enabled) {
        // 准备配置
        AuthProperties properties = new AuthProperties();
        properties.getLdap().setEnabled(enabled);
        properties.getLdap().setUrl("ldap://localhost:389");
        properties.getLdap().setUserDnPattern("uid={0},ou=user,dc=ricewines,dc=github,dc=io");
        // 返回被测认证器
        return new OpenLdapAuthenticator(properties);
    }

    @Test
    void testIsEnabledReflectsConfig() {
        // 开关为 true 时启用
        assertTrue(build(true).isEnabled());
        // 开关为 false 时关闭
        assertFalse(build(false).isEnabled());
    }

    @Test
    void testBlankPasswordRejectedWithoutNetwork() {
        // 空密码或空用户名必须直接失败，防止匿名绑定误判
        OpenLdapAuthenticator authenticator = build(true);
        assertEquals(Optional.empty(), authenticator.authenticate("onkel", ""));
        assertEquals(Optional.empty(), authenticator.authenticate("onkel", "   "));
        assertEquals(Optional.empty(), authenticator.authenticate("", "poolpool"));
    }

    @Test
    void testDisabledRejectedWithoutNetwork() {
        // 未启用时直接返回空
        assertEquals(Optional.empty(), build(false).authenticate("onkel", "poolpool"));
    }

    @Test
    void testResolveDnReplacesPlaceholder() {
        // {0} 占位符被替换为用户名
        assertEquals("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io", build(true).resolveDn("onkel"));
    }

    @Test
    void testResolveDnEscapesSpecialCharacters() {
        // 含逗号的用户名需按 RFC 4514 转义，防止目录路径注入
        assertEquals("uid=a\\,b,ou=user,dc=ricewines,dc=github,dc=io", build(true).resolveDn("a,b"));
    }

    @Test
    void testResolveDnSupportsUsernamePlaceholder() {
        // 支持 {username} 占位写法
        AuthProperties properties = new AuthProperties();
        properties.getLdap().setUserDnPattern("uid={username},ou=user,dc=ricewines,dc=github,dc=io");
        OpenLdapAuthenticator authenticator = new OpenLdapAuthenticator(properties);
        assertEquals("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io", authenticator.resolveDn("onkel"));
    }
}
