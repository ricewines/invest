package io.github.ricewines.auth.ldap;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// OpenLDAP 目录工具测试：SSHA 摘要与过滤器转义（池老师出品）
class OpenLdapDirectoryTest {

    @Test
    void testEncodeSshaFormatAndVerification() throws Exception {
        // 编码后带 {SSHA} 前缀，且同密码两次加盐结果不同
        String first = OpenLdapDirectory.encodeSsha("Passw0rd!2026");
        String second = OpenLdapDirectory.encodeSsha("Passw0rd!2026");
        assertTrue(first.startsWith("{SSHA}"));
        assertNotEquals(first, second);
        // 取出哈希与盐，重新计算校验应一致
        byte[] decoded = Base64.getDecoder().decode(first.substring("{SSHA}".length()));
        byte[] hash = new byte[20];
        byte[] salt = new byte[decoded.length - 20];
        System.arraycopy(decoded, 0, hash, 0, 20);
        System.arraycopy(decoded, 20, salt, 0, salt.length);
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        digest.update("Passw0rd!2026".getBytes(StandardCharsets.UTF_8));
        digest.update(salt);
        assertEquals(new String(hash, StandardCharsets.ISO_8859_1),
                new String(digest.digest(), StandardCharsets.ISO_8859_1));
    }

    @Test
    void testEscapeFilterValue() {
        // 特殊字符须按 RFC 4515 转义，防止过滤器注入
        assertEquals("a\\2ab\\28c\\29\\5cd", OpenLdapDirectory.escapeFilterValue("a*b(c)\\d"));
        assertEquals("user@example.com", OpenLdapDirectory.escapeFilterValue("user@example.com"));
        assertEquals("", OpenLdapDirectory.escapeFilterValue(null));
    }
}
