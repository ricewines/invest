package io.github.ricewines.auth.sender;

import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.enums.VerifyScene;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/// 邮箱验证码发送器测试（池老师出品）：校验发件人取自 spring.mail.username
class EmailCodeSenderTest {

    /// Mock 邮件发送器
    private JavaMailSender mailSender;
    /// 待测发送器
    private EmailCodeSender sender;

    /// 初始化测试对象
    @BeforeEach
    void setUp() {
        // 创建 Mock 邮件发送器
        mailSender = mock(JavaMailSender.class);
        // 创建认证配置并设置验证码有效期
        AuthProperties properties = new AuthProperties();
        // 发起构造，传入带空格的邮箱模拟配置噪音
        sender = new EmailCodeSender(mailSender, properties, " qazcxh@163.com ");
    }

    /// 场景应为 EMAIL
    @Test
    void sceneShouldBeEmail() {
        // 断言场景枚举值
        assertEquals(VerifyScene.EMAIL, sender.scene());
    }

    /// 发送时发件人必须等于 SMTP 授权账号
    @Test
    void sendShouldUseAuthorizedUserAsFrom() {
        // 调用发送
        sender.send("user@example.com", "123456");
        // 捕获发送的邮件消息
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        // 校验发送一次
        verify(mailSender).send(captor.capture());
        // 取出邮件消息
        SimpleMailMessage message = captor.getValue();
        // 发件人必须被显式设置且已去除空白
        assertEquals("qazcxh@163.com", message.getFrom());
        // 收件人正确
        assertEquals("user@example.com", message.getTo()[0]);
        // 正文包含验证码
        assertTrue(message.getText().contains("123456"));
    }

    /// 底层发送异常应包装为统一的 IllegalStateException
    @Test
    void sendFailureShouldBeWrapped() {
        // 模拟 SMTP 553 发送失败
        doThrow(new MailSendException("553 Mail from must equal authorized user")).when(mailSender).send(any(SimpleMailMessage.class));
        // 断言抛出统一异常
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> sender.send("user@example.com", "123456"));
        // 断言异常消息
        assertEquals("验证码发送失败，请稍后重试", ex.getMessage());
    }
}
