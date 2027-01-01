package io.github.ricewines.auth.sender;

import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.enums.VerifyScene;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/// 邮箱验证码发送通道：基于 Spring JavaMailSender（池老师出品）
///
/// 默认启用（auth.code.dev-mode=false 或未配置），SMTP 配置见 application.yaml。
@Slf4j
@Component
@ConditionalOnProperty(prefix = "auth.code", name = "dev-mode", havingValue = "false", matchIfMissing = true)
public class EmailCodeSender implements CodeSender {

    /// Spring 邮件发送器
    private final JavaMailSender mailSender;
    /// 认证中心配置
    private final AuthProperties authProperties;
    /// 发件人地址：必须与 SMTP 授权账号一致（163/QQ 要求 MAIL FROM 等于登录用户，否则报 553）
    private final String mailFrom;

    /// 构造注入：显式接收 spring.mail.username 作为发件人
    public EmailCodeSender(JavaMailSender mailSender,
                           AuthProperties authProperties,
                           @Value("${spring.mail.username}") String mailFrom) {
        // 保存邮件发送器
        this.mailSender = mailSender;
        // 保存认证配置
        this.authProperties = authProperties;
        // 去掉首尾空白，避免配置中多余空格导致 553
        this.mailFrom = mailFrom == null ? "" : mailFrom.trim();
    }

    /// 支持的场景：邮箱
    @Override
    public VerifyScene scene() {
        // 仅处理邮箱验证码场景
        return VerifyScene.EMAIL;
    }

    /// 发送邮箱验证码
    @Override
    public void send(String target, String code) {
        // 构建简单文本邮件
        SimpleMailMessage message = new SimpleMailMessage();
        // 显式设置发件人，保证与 SMTP 授权用户一致，规避 553 Mail from must equal authorized user
        message.setFrom(mailFrom);
        // 设置收件人
        message.setTo(target);
        // 设置邮件主题
        message.setSubject("【Invest】邮箱验证码");
        // 设置邮件正文，包含验证码与有效期
        message.setText("您的验证码是：" + code + "，有效期 " + authProperties.getCode().getTtlSeconds() + " 秒，请勿转发。");
        try {
            // 调用邮件发送器发送
            mailSender.send(message);
            // 记录发送成功日志
            log.info("邮箱验证码已发送：{}", target);
        } catch (Exception e) {
            // 记录发送失败日志（保留原始异常）
            log.error("邮箱验证码发送失败：{}", target, e);
            // 统一抛出业务可识别异常，避免泄露 SMTP 细节
            throw new IllegalStateException("验证码发送失败，请稍后重试", e);
        }
    }
}
