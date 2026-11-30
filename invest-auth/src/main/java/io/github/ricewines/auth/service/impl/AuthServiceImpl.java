package io.github.ricewines.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.enums.ChangeType;
import io.github.ricewines.auth.constant.enums.TokenType;
import io.github.ricewines.auth.constant.enums.VerifyScene;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.dto.LoginRequest;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.model.dto.TokenPair;
import io.github.ricewines.auth.model.po.AuthClient;
import io.github.ricewines.auth.model.po.AuthUserEmail;
import io.github.ricewines.auth.model.po.AuthUserPhone;
import io.github.ricewines.auth.repository.AuthClientRepository;
import io.github.ricewines.auth.repository.AuthUserEmailRepository;
import io.github.ricewines.auth.repository.AuthUserPhoneRepository;
import io.github.ricewines.auth.repository.AuthUserRepository;
import io.github.ricewines.auth.service.AuthService;
import io.github.ricewines.auth.service.TokenService;
import io.github.ricewines.auth.service.VerifyCodeService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Pattern;

/// 统一认证服务实现
@Slf4j
@Service
@AllArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^1[3-9]\\d{9}$");

    private final AuthClientRepository authClientRepository;
    private final AuthUserRepository authUserRepository;
    private final AuthUserEmailRepository emailRepository;
    private final AuthUserPhoneRepository phoneRepository;
    private final VerifyCodeService verifyCodeService;
    private final TokenService tokenService;
    private final AuthProperties authProperties;

    @Override
    public void sendCode(String clientId, String scene, String target) {
        // 1. 校验接入系统
        verifyClient(clientId);
        // 2. 解析场景并校验目标格式
        VerifyScene verifyScene = VerifyScene.of(scene);
        validateTarget(verifyScene, target);
        // 3. 发送验证码
        verifyCodeService.sendCode(verifyScene, target);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPair login(LoginRequest request) {
        // 1. 校验接入系统
        verifyClient(request.getClientId());
        // 2. 解析场景并校验目标格式
        VerifyScene scene = VerifyScene.of(request.getScene());
        validateTarget(scene, request.getTarget());
        // 3. 校验验证码
        if (!verifyCodeService.verifyCode(scene, request.getTarget(), request.getCode())) {
            throw new AuthException("验证码错误或已过期");
        }
        // 4. 查找或创建用户（首次登录自动注册）
        Long userId = resolveUser(scene, request.getTarget());
        // 5. 签发令牌对
        return issueTokenPair(userId, request.getClientId());
    }

    @Override
    public TokenPair refresh(String refreshToken) {
        // 1. 解析并校验 refreshToken 类型
        TokenClaims claims = tokenService.parseAndCheckType(refreshToken, TokenType.REFRESH);
        // 2. 黑名单校验
        if (verifyCodeService.isBlacklisted(claims.getJti())) {
            throw new AuthException("令牌已失效，请重新登录");
        }
        // 3. 校验接入系统仍启用
        verifyClient(claims.getClientId());
        // 4. 重新签发令牌对
        return issueTokenPair(claims.getUserId(), claims.getClientId());
    }

    @Override
    public void logout(String accessToken) {
        TokenClaims claims = tokenService.parseAndCheckType(accessToken, TokenType.ACCESS);
        long ttlMillis = Math.max(0, claims.getExpiresAt() - System.currentTimeMillis());
        verifyCodeService.blacklist(claims.getJti(), ttlMillis);
        log.info("用户 {} 登出，令牌 {} 已加入黑名单", claims.getUserId(), claims.getJti());
    }

    @Override
    public TokenClaims validateToken(String token, String clientIdOpt) {
        TokenClaims claims = tokenService.parseAndCheckType(token, TokenType.ACCESS);
        // 黑名单校验
        if (verifyCodeService.isBlacklisted(claims.getJti())) {
            throw new AuthException("令牌已登出");
        }
        // 多系统隔离：若调用方指定了 clientId，则必须与令牌中的一致
        if (StrUtil.isNotBlank(clientIdOpt) && !clientIdOpt.equals(claims.getClientId())) {
            throw new AuthException("令牌与接入系统不匹配");
        }
        return claims;
    }

    /// 校验接入系统是否启用
    private void verifyClient(String clientId) {
        if (StrUtil.isBlank(clientId)) {
            throw new AuthException("clientId 不能为空");
        }
        Optional<AuthClient> client = authClientRepository.findEnabledByClientId(clientId);
        if (client.isEmpty()) {
            throw new AuthException("接入系统未注册或已禁用：" + clientId);
        }
    }

    /// 查找用户，不存在则按场景自动注册（时态表：查当前版本，首次注册写入 BIND 版本）
    private Long resolveUser(VerifyScene scene, String target) {
        // 1. 按时态表当前版本查找身份
        Optional<Long> existing = scene == VerifyScene.EMAIL
                ? emailRepository.findCurrentByEmail(target).map(AuthUserEmail::getUserId)
                : phoneRepository.findCurrentByPhone(target).map(AuthUserPhone::getUserId);
        if (existing.isPresent()) {
            return existing.get();
        }

        // 2. 首次登录：创建主体 + 写入该身份版本（同一事务）
        //    该值若曾被他人释放过，标记为 REBIND，否则 BIND
        LocalDateTime now = LocalDateTime.now();
        Long userId = authUserRepository.insert(now);
        ChangeType changeType;
        if (scene == VerifyScene.EMAIL) {
            changeType = emailRepository.hasHistory(target) ? ChangeType.REBIND : ChangeType.BIND;
            emailRepository.insertVersion(userId, target, changeType, now);
        } else {
            changeType = phoneRepository.hasHistory(target) ? ChangeType.REBIND : ChangeType.BIND;
            phoneRepository.insertVersion(userId, target, changeType, now);
        }
        log.info("新用户自动注册成功：userId={}, scene={}, target={}, changeType={}",
                userId, scene.getLabel(), target, changeType.name());
        return userId;
    }

    /// 签发令牌对
    private TokenPair issueTokenPair(Long userId, String clientId) {
        String accessToken = tokenService.issue(userId, clientId, TokenType.ACCESS);
        String refreshToken = tokenService.issue(userId, clientId, TokenType.REFRESH);
        return TokenPair.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(authProperties.getJwt().getAccessTtl().getSeconds())
                .userId(userId)
                .clientId(clientId)
                .build();
    }

    /// 校验目标格式
    private void validateTarget(VerifyScene scene, String target) {
        boolean valid = switch (scene) {
            case EMAIL -> EMAIL_PATTERN.matcher(target).matches();
            case PHONE -> PHONE_PATTERN.matcher(target).matches();
        };
        if (!valid) {
            throw new AuthException(scene.getLabel() + "格式不正确：" + target);
        }
    }
}
