package io.github.ricewines.auth.controller;

import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.dto.EmailRegisterRequest;
import io.github.ricewines.auth.model.dto.LdapLoginRequest;
import io.github.ricewines.auth.model.dto.LoginRequest;
import io.github.ricewines.auth.model.dto.PasswordLoginRequest;
import io.github.ricewines.auth.model.dto.PasswordRegisterRequest;
import io.github.ricewines.auth.model.dto.RefreshTokenRequest;
import io.github.ricewines.auth.model.dto.SendCodeRequest;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.model.dto.TokenPair;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/// 统一认证对外接口（声明式，可供其他系统通过 HTTP Client 直接调用）（池老师出品）
@HttpExchange("auth")
public interface AuthController {

    /// 发送验证码
    @PostExchange("send-code")
    R<Void> sendCode(@Valid @RequestBody SendCodeRequest request);

    /// 验证码登录（兼容旧版：邮箱/手机 + 验证码）
    @PostExchange("login")
    R<TokenPair> login(@Valid @RequestBody LoginRequest request);

    /// 账号密码注册（可选同时设置邮箱，邮箱需验证码）
    @PostExchange("register/password")
    R<TokenPair> registerByPassword(@Valid @RequestBody PasswordRegisterRequest request);

    /// 邮箱 + 验证码注册
    @PostExchange("register/email")
    R<TokenPair> registerByEmail(@Valid @RequestBody EmailRegisterRequest request);

    /// 账号密码登录（账号支持用户名或邮箱）
    @PostExchange("login/password")
    R<TokenPair> loginByPassword(@Valid @RequestBody PasswordLoginRequest request);

    /// LDAP（OpenLDAP）登录
    @PostExchange("login/ldap")
    R<TokenPair> loginByLdap(@Valid @RequestBody LdapLoginRequest request);

    /// 刷新令牌
    @PostExchange("refresh")
    R<TokenPair> refresh(@Valid @RequestBody RefreshTokenRequest request);

    /// 登出
    @PostExchange("logout")
    R<Void> logout(@RequestHeader("Authorization") String authorization);

    /// 校验令牌（供其他系统服务端调用，实现单点登录/统一鉴权）
    ///
    /// @param authorization Bearer 令牌
    /// @param clientId      期望的接入系统标识（可选，用于隔离校验）
    @PostExchange("validate")
    R<TokenClaims> validate(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Auth-Client-Id", required = false) String clientId);
}
