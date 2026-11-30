package io.github.ricewines.auth.service.impl;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.AuthConstant;
import io.github.ricewines.auth.constant.enums.VerifyScene;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.sender.CodeSender;
import io.github.ricewines.auth.service.VerifyCodeService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.TimeUnit;

/// 验证码服务实现：Redis 存储 + 发送频率限制 + 尝试次数控制
@Slf4j
@Service
@AllArgsConstructor
public class VerifyCodeServiceImpl implements VerifyCodeService {

    private final StringRedisTemplate redisTemplate;
    private final AuthProperties authProperties;
    private final List<CodeSender> codeSenders;

    @Override
    public void sendCode(VerifyScene scene, String target) {
        AuthProperties.Code config = authProperties.getCode();

        // 1. 发送频率限制（防止短信/邮件轰炸）
        String limitKey = AuthConstant.SEND_LIMIT_KEY_PREFIX + scene.getCode() + ":" + target;
        Object lastSend = redisTemplate.opsForValue().get(limitKey);
        if (lastSend != null) {
            throw new AuthException("发送过于频繁，请 " + config.getSendIntervalSeconds() + " 秒后重试");
        }

        // 2. 生成验证码
        String code = config.isDevMode()
                ? AuthConstant.DEV_FIXED_CODE
                : RandomUtil.randomNumbers(config.getLength());

        // 3. 存储验证码（覆盖旧码）
        String codeKey = codeKey(scene, target);
        redisTemplate.opsForValue().set(codeKey, code, config.getTtlSeconds(), TimeUnit.SECONDS);

        // 4. 设置发送间隔（若验证码过期，间隔自动失效；这里取两者较大）
        int interval = Math.max(config.getSendIntervalSeconds(), 1);
        redisTemplate.opsForValue().set(limitKey, "1", interval, TimeUnit.SECONDS);

        // 5. 清理旧的尝试次数
        redisTemplate.delete(AuthConstant.VERIFY_FAIL_KEY_PREFIX + scene.getCode() + ":" + target);

        // 6. 路由到发送通道
        CodeSender sender = resolveSender(scene);
        sender.send(target, code);
    }

    @Override
    public boolean verifyCode(VerifyScene scene, String target, String code) {
        AuthProperties.Code config = authProperties.getCode();
        String codeKey = codeKey(scene, target);
        String stored = redisTemplate.opsForValue().get(codeKey);
        if (StrUtil.isBlank(stored)) {
            return false;
        }

        // 尝试次数控制
        String failKey = AuthConstant.VERIFY_FAIL_KEY_PREFIX + scene.getCode() + ":" + target;
        String failCountStr = redisTemplate.opsForValue().get(failKey);
        int failCount = failCountStr == null ? 0 : Integer.parseInt(failCountStr);
        if (failCount >= config.getMaxAttempts()) {
            redisTemplate.delete(codeKey);
            throw new AuthException("验证码尝试次数过多，请重新发送");
        }

        if (!stored.equals(code)) {
            redisTemplate.opsForValue().increment(failKey);
            redisTemplate.expire(failKey, config.getTtlSeconds(), TimeUnit.SECONDS);
            return false;
        }

        // 校验成功：消费验证码（一次性）
        redisTemplate.delete(codeKey);
        redisTemplate.delete(failKey);
        return true;
    }

    @Override
    public void blacklist(String jti, long ttlMillis) {
        if (ttlMillis <= 0) {
            return;
        }
        redisTemplate.opsForValue().set(
                AuthConstant.TOKEN_BLACKLIST_PREFIX + jti, "1", ttlMillis, TimeUnit.MILLISECONDS);
    }

    @Override
    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(AuthConstant.TOKEN_BLACKLIST_PREFIX + jti));
    }

    /// 按场景路由发送通道：优先精确匹配，dev 通道兜底
    private CodeSender resolveSender(VerifyScene scene) {
        return codeSenders.stream()
                .filter(sender -> sender.supports(scene))
                .findFirst()
                .orElseThrow(() -> new AuthException("未找到验证码发送通道：" + scene.getLabel()));
    }

    private String codeKey(VerifyScene scene, String target) {
        return AuthConstant.CODE_KEY_PREFIX + scene.getCode() + ":" + target;
    }
}
