package io.github.ricewines.auth;

import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.enums.TokenType;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.service.TokenService;
import io.github.ricewines.auth.service.impl.TokenServiceImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/// 令牌服务单元测试：不依赖 Redis / 数据库，验证 JWT 核心逻辑
class TokenServiceTest {

    private final AuthProperties props = new AuthProperties();
    private final TokenService tokenService = new TokenServiceImpl(props);

    @Test
    void testIssueAndParseAccessToken() {
        String token = tokenService.issue(1001L, "invest-page", TokenType.ACCESS);
        assertNotNull(token);
        assertFalse(token.isBlank());

        TokenClaims claims = tokenService.parse(token);
        assertEquals(1001L, claims.getUserId());
        assertEquals("invest-page", claims.getClientId());
        assertEquals(TokenType.ACCESS, claims.getTokenType());
        assertNotNull(claims.getJti());
        assertTrue(claims.getExpiresAt() > System.currentTimeMillis());
    }

    @Test
    void testParseAndCheckType() {
        String access = tokenService.issue(1001L, "invest-page", TokenType.ACCESS);
        String refresh = tokenService.issue(1001L, "invest-page", TokenType.REFRESH);

        assertEquals(TokenType.ACCESS, tokenService.parseAndCheckType(access, TokenType.ACCESS).getTokenType());
        assertEquals(TokenType.REFRESH, tokenService.parseAndCheckType(refresh, TokenType.REFRESH).getTokenType());

        assertThrows(AuthException.class, () -> tokenService.parseAndCheckType(access, TokenType.REFRESH));
    }

    @Test
    void testTamperedTokenRejected() {
        String token = tokenService.issue(1001L, "invest-page", TokenType.ACCESS);
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThrows(AuthException.class, () -> tokenService.parse(tampered));
    }

    @Test
    void testBlankTokenRejected() {
        assertThrows(AuthException.class, () -> tokenService.parse(""));
    }

    @Test
    void testClientIdIsolation() {
        String tokenA = tokenService.issue(1001L, "app-a", TokenType.ACCESS);
        String tokenB = tokenService.issue(1002L, "app-b", TokenType.ACCESS);
        assertEquals("app-a", tokenService.parse(tokenA).getClientId());
        assertEquals("app-b", tokenService.parse(tokenB).getClientId());
    }
}
