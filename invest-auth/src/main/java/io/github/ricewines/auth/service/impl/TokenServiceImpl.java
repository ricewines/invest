package io.github.ricewines.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTUtil;
import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.AuthConstant;
import io.github.ricewines.auth.constant.enums.TokenType;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.service.TokenService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Date;

/// JWT 令牌服务实现（Hutool JWT，HMAC-SHA256）
@Service
@AllArgsConstructor
public class TokenServiceImpl implements TokenService {

    private final AuthProperties authProperties;

    @Override
    public String issue(Long userId, String clientId, TokenType type) {
        long ttlMillis = type == TokenType.REFRESH
                ? authProperties.getJwt().getRefreshTtl().toMillis()
                : authProperties.getJwt().getAccessTtl().toMillis();
        long now = System.currentTimeMillis();
        String jti = cn.hutool.core.util.IdUtil.getSnowflakeNextIdStr();

        return JWT.create()
                .setPayload(AuthConstant.PAYLOAD_USER_ID, String.valueOf(userId))
                .setPayload(AuthConstant.PAYLOAD_CLIENT_ID, clientId)
                .setPayload(AuthConstant.PAYLOAD_TOKEN_TYPE, type.name())
                .setPayload(AuthConstant.PAYLOAD_JTI, jti)
                .setIssuedAt(new Date(now))
                .setExpiresAt(new Date(now + ttlMillis))
                .setKey(secretBytes())
                .sign();
    }

    @Override
    public TokenClaims parse(String token) {
        if (StrUtil.isBlank(token)) {
            throw new AuthException("令牌不能为空");
        }
        try {
            JWT jwt = JWTUtil.parseToken(token);
            // verify() 校验签名；过期时间手动校验，避免依赖 Hutool 版本间 validate() 签名差异
            boolean valid = jwt.setKey(secretBytes()).verify();
            if (!valid) {
                throw new AuthException("令牌签名无效");
            }
            long expiresAt = parseExpiresAt(jwt);
            if (expiresAt > 0 && System.currentTimeMillis() > expiresAt) {
                throw new AuthException("令牌已过期");
            }
            String userIdStr = String.valueOf(jwt.getPayload(AuthConstant.PAYLOAD_USER_ID));
            String clientId = String.valueOf(jwt.getPayload(AuthConstant.PAYLOAD_CLIENT_ID));
            String tokenType = String.valueOf(jwt.getPayload(AuthConstant.PAYLOAD_TOKEN_TYPE));
            String jti = String.valueOf(jwt.getPayload(AuthConstant.PAYLOAD_JTI));

            return TokenClaims.builder()
                    .userId(Long.valueOf(userIdStr))
                    .clientId(clientId)
                    .tokenType(TokenType.valueOf(tokenType))
                    .jti(jti)
                    .expiresAt(expiresAt)
                    .build();
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthException("令牌无效或已过期", e);
        }
    }

    @Override
    public TokenClaims parseAndCheckType(String token, TokenType expectedType) {
        TokenClaims claims = parse(token);
        if (claims.getTokenType() != expectedType) {
            throw new AuthException("令牌类型不匹配，要求：" + expectedType.name());
        }
        return claims;
    }

    private long parseExpiresAt(JWT jwt) {
        Object exp = jwt.getPayload("exp");
        if (exp instanceof Number number) {
            return number.longValue() * 1000L;
        }
        return 0L;
    }

    private byte[] secretBytes() {
        return authProperties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
    }
}
