package io.github.ricewines.auth;

import cn.hutool.core.util.StrUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTUtil;
import lombok.AllArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/// 令牌校验器：本地验签 + Redis 黑名单 + clientId 隔离
/// 不依赖远程调用 auth 服务，auth 宕机时已登录用户仍可访问（仅登出失效依赖 Redis）
@Component
@AllArgsConstructor
public class TokenVerifier {

    private final AuthProperties properties;
    private final StringRedisTemplate redisTemplate;

    /// 校验 Bearer 令牌，返回 userId；失败抛出 AuthDeniedException
    public Long verify(String authorization, String expectedClientId) {
        if (StrUtil.isBlank(authorization) || !authorization.startsWith("Bearer ")) {
            throw new AuthDeniedException("缺少 Bearer 令牌");
        }
        String token = authorization.substring(7).trim();
        if (token.isEmpty()) {
            throw new AuthDeniedException("令牌为空");
        }

        try {
            JWT jwt = JWTUtil.parseToken(token);
            boolean signed = jwt.setKey(properties.getJwtSecret().getBytes(StandardCharsets.UTF_8)).verify();
            if (!signed) {
                throw new AuthDeniedException("令牌签名无效");
            }

            Object exp = jwt.getPayload("exp");
            if (exp instanceof Number number && System.currentTimeMillis() > number.longValue() * 1000L) {
                throw new AuthDeniedException("令牌已过期");
            }

            String tokenType = String.valueOf(jwt.getPayload("tokenType"));
            if (!"ACCESS".equals(tokenType)) {
                throw new AuthDeniedException("仅接受访问令牌");
            }

            String jti = String.valueOf(jwt.getPayload("jti"));
            if (redisTemplate.hasKey(properties.getBlacklistPrefix() + jti)) {
                throw new AuthDeniedException("令牌已登出");
            }

            String tokenClientId = String.valueOf(jwt.getPayload("clientId"));
            String expect = StrUtil.isNotBlank(expectedClientId) ? expectedClientId : properties.getClientId();
            if (!expect.equals(tokenClientId)) {
                throw new AuthDeniedException("令牌与当前系统不匹配");
            }

            return Long.valueOf(String.valueOf(jwt.getPayload("userId")));
        } catch (AuthDeniedException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthDeniedException("令牌无效", e);
        }
    }

    /// 鉴权被拒异常（配合拦截器返回 401）
    public static class AuthDeniedException extends RuntimeException {
        public AuthDeniedException(String message) {
            super(message);
        }

        public AuthDeniedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
