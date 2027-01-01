package io.github.ricewines.auth.sender;

import io.github.ricewines.auth.constant.enums.VerifyScene;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/// 手机短信验证码发送通道（生产环境占位实现）
///
/// 默认启用（auth.code.dev-mode=false 或未配置）。当前为占位实现，接入第三方短信平台时：
/// 1. 在此注入短信服务商 SDK（阿里云 / 腾讯云 / 短信宝等）；
/// 2. 调用 send 接口下发验证码；
/// 3. 密钥通过环境变量注入，禁止硬编码。
@Slf4j
@Component
@ConditionalOnProperty(prefix = "auth.code", name = "dev-mode", havingValue = "false", matchIfMissing = true)
public class SmsCodeSender implements CodeSender {

    @Override
    public VerifyScene scene() {
        return VerifyScene.PHONE;
    }

    @Override
    public void send(String target, String code) {
        // TODO 接入真实短信服务商 SDK 后，替换下面的日志输出
        log.warn("短信通道尚未接入第三方服务商，验证码未真实下发。target={}, code={}", target, code);
        throw new IllegalStateException("短信通道未配置，请联系管理员");
    }
}
