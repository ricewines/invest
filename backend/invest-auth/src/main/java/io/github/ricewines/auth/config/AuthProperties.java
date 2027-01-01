package io.github.ricewines.auth.config;

import io.github.ricewines.auth.constant.AuthConstant;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/// 认证中心配置项，前缀 auth
@Data
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    /// JWT 配置
    private Jwt jwt = new Jwt();

    /// 验证码配置
    private Code code = new Code();

    /// LDAP（OpenLDAP）认证配置
    private Ldap ldap = new Ldap();

    /// JWT 配置
    @Data
    public static class Jwt {
        /// 签名密钥，生产环境必须通过环境变量注入，长度建议 >= 32 字节
        private String secret = "invest-auth-dev-secret-change-me-in-prod-2026";
        /// 访问令牌有效期
        private Duration accessTtl = Duration.ofHours(2);
        /// 刷新令牌有效期
        private Duration refreshTtl = Duration.ofDays(7);
        /// 签发者
        private String issuer = "invest-auth";
    }

    /// 验证码配置
    @Data
    public static class Code {
        /// 是否为开发模式（固定验证码 123456，且不真正发送）；默认关闭，本地开发 profile 可开启
        private boolean devMode = false;
        /// 验证码有效期（秒）
        private int ttlSeconds = AuthConstant.CODE_TTL_SECONDS;
        /// 同一目标发送间隔（秒）
        private int sendIntervalSeconds = AuthConstant.SEND_INTERVAL_SECONDS;
        /// 验证码位数
        private int length = 6;
        /// 最大尝试次数
        private int maxAttempts = AuthConstant.MAX_VERIFY_ATTEMPTS;
    }

    /// LDAP 配置
    @Data
    public static class Ldap {
        /// 是否启用 LDAP 认证
        private boolean enabled = true;
        /// LDAP 服务地址，多地址用逗号分隔（如 ldap://localhost:389）
        private String url = "ldap://localhost:389";
        /// 目录根后缀（dc=...）
        private String baseDn = "dc=ricewines,dc=github,dc=io";
        /// 用户 DN 模板，{0} 或 {username} 为用户名占位符
        private String userDnPattern = "uid={0},ou=user,dc=ricewines,dc=github,dc=io";
        /// 用户条目所在父节点（用于管理员检索与写入目录）
        private String userBaseDn = "ou=user,dc=ricewines,dc=github,dc=io";
        /// 目录管理员 DN（用于检索、创建、修改、删除用户条目）
        private String adminDn = "cn=admin,dc=ricewines,dc=github,dc=io";
        /// 目录管理员密码（生产环境通过环境变量注入）
        private String adminPassword = "poolpool";
        /// 连接超时（毫秒）
        private int connectTimeoutMillis = 3000;
        /// 读取超时（毫秒）
        private int readTimeoutMillis = 5000;
    }
}
