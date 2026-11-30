package io.github.ricewines.auth.controller;

import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.dto.LoginRequest;
import io.github.ricewines.auth.model.dto.RefreshTokenRequest;
import io.github.ricewines.auth.model.dto.SendCodeRequest;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.model.dto.TokenPair;
import io.github.ricewines.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

/// 统一认证控制器实现
@RestController
@AllArgsConstructor
public class AuthControllerImpl implements AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;

    @Override
    public R<Void> sendCode(@Valid SendCodeRequest request) {
        try {
            authService.sendCode(request.getClientId(), request.getScene(), request.getTarget());
            return R.ok(null, "验证码发送成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> login(@Valid LoginRequest request) {
        try {
            return R.ok(authService.login(request), "登录成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenPair> refresh(@Valid RefreshTokenRequest request) {
        try {
            return R.ok(authService.refresh(request.getRefreshToken()), "刷新成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<Void> logout(String authorization) {
        try {
            authService.logout(resolveToken(authorization));
            return R.ok(null, "登出成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<TokenClaims> validate(String authorization, String clientId) {
        try {
            return R.ok(authService.validateToken(resolveToken(authorization), clientId));
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    /// 从 Authorization 头提取 Bearer 令牌
    private String resolveToken(String authorization) {
        if (StrUtil.isBlank(authorization)) {
            throw new AuthException("缺少 Authorization 请求头");
        }
        if (authorization.startsWith(BEARER_PREFIX)) {
            return authorization.substring(BEARER_PREFIX.length()).trim();
        }
        return authorization.trim();
    }
}
