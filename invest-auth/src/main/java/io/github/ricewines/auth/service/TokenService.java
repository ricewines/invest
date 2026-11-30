package io.github.ricewines.auth.service;

import io.github.ricewines.auth.constant.enums.TokenType;
import io.github.ricewines.auth.model.dto.TokenClaims;

/// JWT 令牌服务：签发、解析、校验
public interface TokenService {

    /// 签发令牌
    ///
    /// @param userId    用户ID
    /// @param clientId  接入系统标识
    /// @param type      令牌类型
    /// @return 令牌字符串
    String issue(Long userId, String clientId, TokenType type);

    /// 解析令牌（不校验黑名单，仅校验签名与有效期）
    ///
    /// @param token 令牌字符串
    /// @return 令牌声明
    /// @throws io.github.ricewines.auth.exception.AuthException 令牌无效或过期
    TokenClaims parse(String token);

    /// 校验令牌是否为指定类型
    TokenClaims parseAndCheckType(String token, TokenType expectedType);
}
