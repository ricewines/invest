package io.github.ricewines.auth.service;

import io.github.ricewines.auth.model.dto.EmailRegisterRequest;
import io.github.ricewines.auth.model.dto.LdapLoginRequest;
import io.github.ricewines.auth.model.dto.LoginRequest;
import io.github.ricewines.auth.model.dto.PasswordLoginRequest;
import io.github.ricewines.auth.model.dto.PasswordRegisterRequest;
import io.github.ricewines.auth.model.dto.SetPasswordRequest;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.model.dto.TokenPair;

/// 统一认证服务：登录、注册、刷新、登出、令牌校验（池老师出品）
public interface AuthService {

    /// 发送验证码（校验 clientId 与 target 格式）
    void sendCode(String clientId, String scene, String target);

    /// 验证码登录：校验验证码 -> 查找/创建用户 -> 签发令牌对
    TokenPair login(LoginRequest request);

    /// 账号密码注册（可选同时设置邮箱，邮箱需验证码验证）
    TokenPair registerByPassword(PasswordRegisterRequest request);

    /// 邮箱 + 验证码注册
    TokenPair registerByEmail(EmailRegisterRequest request);

    /// 账号密码登录（账号支持用户名或已绑定邮箱）
    TokenPair loginByPassword(PasswordLoginRequest request);

    /// LDAP（OpenLDAP）登录：目录绑定成功后映射/自动建立本地用户
    TokenPair loginByLdap(LdapLoginRequest request);

    /// 为已有用户设置 / 绑定邮箱（必须通过邮箱验证码验证）
    void bindEmail(Long userId, String email, String code);

    /// 为已登录用户设置 / 修改账号密码（邮箱注册或 LDAP 用户可借此启用密码登录）
    ///
    /// @param authorization Bearer 访问令牌
    /// @param request       用户名（可选）与密码
    void setPassword(String authorization, SetPasswordRequest request);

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
