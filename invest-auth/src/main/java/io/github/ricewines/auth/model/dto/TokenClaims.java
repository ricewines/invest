package io.github.ricewines.auth.model.dto;

import io.github.ricewines.auth.constant.enums.TokenType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/// 令牌解析后的身份声明：供其他系统通过 token 换取用户身份
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenClaims {

    /// 用户ID
    private Long userId;
    /// 接入系统标识（用于隔离，防止 token 跨系统使用）
    private String clientId;
    /// 令牌类型
    private TokenType tokenType;
    /// 令牌唯一ID（用于黑名单/登出）
    private String jti;
    /// 过期时间戳（毫秒）
    private long expiresAt;
}
