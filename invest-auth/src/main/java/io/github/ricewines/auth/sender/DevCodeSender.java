package io.github.ricewines.auth.sender;

import io.github.ricewines.auth.constant.enums.VerifyScene;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/// 开发环境验证码通道：不真实发送，仅日志打印固定验证码 123456
///
/// dev 模式启用（auth.code.dev-mode=true，默认值），同时覆盖邮箱和手机场景。
/// 验证码值由 VerifyCodeService 使用固定码生成，此处仅负责"发出"动作。
@Slf4j
@Component
@ConditionalOnProperty(prefix = "auth.code", name = "dev-mode", havingValue = "true", matchIfMissing = true)
public class DevCodeSender implements CodeSender {

    /// dev 通道覆盖所有场景
    @Override
    public VerifyScene scene() {
        return null;
    }

    /// dev 通道支持所有场景
    public boolean supports(VerifyScene ignored) {
        return true;
    }

    @Override
    public void send(String target, String code) {
        log.info("【DEV 验证码通道】目标={} 验证码={}（未真实发送）", target, code);
    }
}
