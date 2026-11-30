package io.github.ricewines.auth.service;

import io.github.ricewines.auth.constant.enums.VerifyScene;
import io.github.ricewines.auth.model.dto.LoginRequest;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.model.dto.TokenPair;

/// 统一认证服务：登录、注册、刷新、登出、令牌校验
public interface AuthService {

    /// 发送验证码（校验 clientId 与 target 格式）
    void sendCode(String clientId, String scene, String target);

    /// 验证码登录：校验验证码 -> 查找/创建用户 -> 签发令牌对
    TokenPair login(LoginRequest request);

    /// 刷新令牌：用 refreshToken 换取新的令牌对
    TokenPair refresh(String refreshToken);

    /// 登出：将当前 accessToken 加入黑名单
    void logout(String accessToken);

    /// 校验令牌（供其他系统通过 HTTP 调用）
    ///
    /// @param token      访问令牌
    /// @param clientIdOpt 期望的接入系统标识，为空则不校验隔离
    TokenClaims validateToken(String token, String clientIdOpt);
}
