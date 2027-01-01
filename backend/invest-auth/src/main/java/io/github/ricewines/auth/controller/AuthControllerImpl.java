package io.github.ricewines.auth.controller;

import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.exception.AuthException;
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
import io.github.ricewines.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

/// 统一认证控制器实现（池老师出品）
@RestController
@AllArgsConstructor
public class AuthControllerImpl implements AuthController {

    /// Bearer 前缀
    private static final String BEARER_PREFIX = "Bearer ";

    /// 认证服务
    private final AuthService authService;

    @Override
    public R<Void> sendCode(@Valid SendCodeRequest request) {
        try {
            // 发送验证码（邮箱 / 手机场景）
            authService.sendCode(request.getClientId(), request.getScene(), request.getTarget());
            return R.ok(null, "验证码发送成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> login(@Valid LoginRequest request) {
        try {
            // 验证码登录（兼容旧版）
            return R.ok(authService.login(request), "登录成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> registerByPassword(@Valid PasswordRegisterRequest request) {
        try {
            // 账号密码注册（可选同时设置邮箱）
            return R.ok(authService.registerByPassword(request), "注册成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> registerByEmail(@Valid EmailRegisterRequest request) {
        try {
            // 邮箱 + 验证码注册
            return R.ok(authService.registerByEmail(request), "注册成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> loginByPassword(@Valid PasswordLoginRequest request) {
        try {
            // 账号密码登录
            return R.ok(authService.loginByPassword(request), "登录成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> loginByLdap(@Valid LdapLoginRequest request) {
        try {
            // LDAP 登录
            return R.ok(authService.loginByLdap(request), "登录成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> refresh(@Valid RefreshTokenRequest request) {
        try {
            // 刷新令牌
            return R.ok(authService.refresh(request.getRefreshToken()), "刷新成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<Void> logout(String authorization) {
        try {
            // 登出：令牌加入黑名单
            authService.logout(resolveToken(authorization));
            return R.ok(null, "登出成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenClaims> validate(String authorization, String clientId) {
        try {
            // 校验令牌并返回身份声明
            return R.ok(authService.validateToken(resolveToken(authorization), clientId));
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    /// 从 Authorization 头提取 Bearer 令牌
    private String resolveToken(String authorization) {
        // 缺少请求头直接失败
        if (StrUtil.isBlank(authorization)) {
            throw new AuthException("缺少 Authorization 请求头");
        }
        // 带 Bearer 前缀时去掉前缀
        if (authorization.startsWith(BEARER_PREFIX)) {
            return authorization.substring(BEARER_PREFIX.length()).trim();
        }
        // 否则按裸令牌处理
        return authorization.trim();
    }
}
