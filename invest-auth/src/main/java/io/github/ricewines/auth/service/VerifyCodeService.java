package io.github.ricewines.auth.service;

import io.github.ricewines.auth.constant.enums.VerifyScene;

/// 验证码服务：生成、发送、校验
public interface VerifyCodeService {

    /// 发送验证码
    ///
    /// @param scene  场景
    /// @param target 接收目标
    /// @return 本次验证码凭证（demo 环境可直接返回验证码明文）
    void sendCode(VerifyScene scene, String target);

    /// 校验验证码，成功则消费（一次性）
    ///
    /// @param scene  场景
    /// @param target 接收目标
    /// @param code   用户提交的验证码
    /// @return 校验是否通过
    boolean verifyCode(VerifyScene scene, String target, String code);

    /// 将令牌 jti 加入黑名单（登出）
    void blacklist(String jti, long ttlMillis);

    /// 令牌是否已在黑名单
    boolean isBlacklisted(String jti);
}
