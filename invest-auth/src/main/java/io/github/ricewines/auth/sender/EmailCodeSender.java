package io.github.ricewines.auth.sender;

import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.enums.VerifyScene;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/// 邮箱验证码发送通道：基于 Spring JavaMailSender
///
/// 生产环境启用（auth.code.dev-mode=false），SMTP 配置见 application.yaml。
@Slf4j
@Component
@AllArgsConstructor
@ConditionalOnProperty(prefix = "auth.code", name = "dev-mode", havingValue = "false")
public class EmailCodeSender implements CodeSender {

    private final JavaMailSender mailSender;
    private final AuthProperties authProperties;

    @Override
    public VerifyScene scene() {
        return VerifyScene.EMAIL;
    }

    @Override
    public void send(String target, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(target);
        message.setSubject("【Invest】邮箱验证码");
        message.setText("您的验证码是：" + code + "，有效期 " + authProperties.getCode().getTtlSeconds() + " 秒，请勿转发。");
        try {
            mailSender.send(message);
            log.info("邮箱验证码已发送：{}", target);
        } catch (Exception e) {
            log.error("邮箱验证码发送失败：{}", target, e);
            throw new IllegalStateException("验证码发送失败，请稍后重试", e);
        }
    }
}
