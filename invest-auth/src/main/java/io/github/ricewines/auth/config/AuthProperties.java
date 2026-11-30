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
        /// 是否为开发模式（固定验证码 123456，且不真正发送）
        private boolean devMode = true;
        /// 验证码有效期（秒）
        private int ttlSeconds = AuthConstant.CODE_TTL_SECONDS;
        /// 同一目标发送间隔（秒）
        private int sendIntervalSeconds = AuthConstant.SEND_INTERVAL_SECONDS;
        /// 验证码位数
        private int length = 6;
        /// 最大尝试次数
        private int maxAttempts = AuthConstant.MAX_VERIFY_ATTEMPTS;
    }
}
