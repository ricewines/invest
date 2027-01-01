package io.github.ricewines.auth.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/// 令牌对：登录成功后签发
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenPair {

    /// 访问令牌
    private String accessToken;
    /// 刷新令牌
    private String refreshToken;
    /// 令牌类型：Bearer
    private String tokenType;
    /// 访问令牌有效期（秒）
    private long expiresIn;
    /// 用户ID
    private Long userId;
    /// 接入系统标识
    private String clientId;
    /// 资料是否已完善：false 表示邮箱注册后尚未设置用户名与密码，前端需跳转完善资料页
    private Boolean profileCompleted;
}
