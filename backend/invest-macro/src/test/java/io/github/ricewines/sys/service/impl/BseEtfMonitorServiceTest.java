// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.controller.BseEtfClient;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/// 北交所 ETF 监测服务单测（池老师出品）：校验未发现/新发现告警/已告警不重复三种场景
class BseEtfMonitorServiceTest {

    /// 北交所直连客户端替身
    private BseEtfClient bseEtfClient;
    /// 邮件发送器替身
    private JavaMailSender javaMailSender;
    /// Redis 模板替身
    private StringRedisTemplate redisTemplate;
    /// Redis 值操作替身
    private ValueOperations<String, String> valueOperations;
    /// 待测服务
    private BseEtfMonitorService service;

    @BeforeEach
    void setUp() {
        // 初始化替身
        bseEtfClient = mock(BseEtfClient.class);
        javaMailSender = mock(JavaMailSender.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        Environment environment = mock(Environment.class);
        // 绑定 Redis 值操作
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        // 发件人环境变量
        when(environment.getProperty("spring.mail.username", "qazcxh@163.com")).thenReturn("qazcxh@163.com");
        // 邮件发送器返回可写的空 MimeMessage
        when(javaMailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        // 构造待测服务
        service = new BseEtfMonitorService(bseEtfClient, javaMailSender, redisTemplate, new ObjectMapper(), environment);
        // 注入管理员邮箱
        ReflectionTestUtils.setField(service, "adminEmail", "admin@example.com");
    }

    /// 北交所无 ETF 时不应发送邮件
    @Test
    void shouldNotSendEmailWhenNoEtfFound() {
        // 产品栏目无 ETF 入口
        when(bseEtfClient.productPage()).thenReturn("<a title='股票列表'>股票列表</a><a title='债券'>债券</a>");
        // 证券列表仅含普通股票
        when(bseEtfClient.securities(0, "T", "2", "", "xxzqdm", "asc"))
                .thenReturn(jsonp("{\"totalPages\":1,\"content\":[{\"xxzqdm\":\"920000\",\"xxzqjc\":\"安徽凤凰\"}]}"));

        // 执行监测
        List<BseEtfMonitorService.FoundEtf> found = service.monitor();
        // 未发现 ETF，不发邮件
        assertTrue(found.isEmpty());
        verifyNoInteractions(javaMailSender);
    }

    /// 发现 ETF 时应发送管理员邮件并写入 Redis 去重标记
    @Test
    void shouldSendAdminEmailWhenEtfFound() throws Exception {
        // 产品栏目无 ETF 入口
        when(bseEtfClient.productPage()).thenReturn("<html>股票列表 / 债券</html>");
        // 证券列表含北证50ETF
        when(bseEtfClient.securities(0, "T", "2", "", "xxzqdm", "asc"))
                .thenReturn(jsonp("{\"totalPages\":1,\"content\":[{\"xxzqdm\":\"920999\",\"xxzqjc\":\"北证50ETF华夏\"}]}"));
        // 尚未告警过
        when(redisTemplate.hasKey("invest:bse:etf:alerted:920999")).thenReturn(false);

        // 执行监测
        List<BseEtfMonitorService.FoundEtf> found = service.monitor();
        // 应发现 1 只 ETF 并发送 1 封邮件
        assertEquals(1, found.size());
        assertEquals("920999", found.get(0).code());
        assertEquals("北证50ETF华夏", found.get(0).name());
        verify(javaMailSender, times(1)).send(any(MimeMessage.class));
        // 写入 7 天去重标记
        verify(valueOperations).set(eq("invest:bse:etf:alerted:920999"), eq("1"), eq(Duration.ofDays(7)));
    }

    /// 已告警过的 ETF 不应重复发送邮件
    @Test
    void shouldNotRepeatAlertForAlreadyNotifiedEtf() {
        // 产品栏目出现 ETF 入口
        when(bseEtfClient.productPage()).thenReturn("<a title='ETF列表'>ETF列表</a>");
        // 证券列表空
        when(bseEtfClient.securities(0, "T", "2", "", "xxzqdm", "asc"))
                .thenReturn(jsonp("{\"totalPages\":1,\"content\":[]}"));
        // 栏目入口已告警过
        when(redisTemplate.hasKey("invest:bse:etf:alerted:product-column")).thenReturn(true);

        // 执行监测
        List<BseEtfMonitorService.FoundEtf> found = service.monitor();
        // 仍报告发现，但不再发邮件
        assertEquals(1, found.size());
        verifyNoInteractions(javaMailSender);
    }

    /// 包装北交所 JSONP 响应
    private String jsonp(String json) {
        return "null([" + json + "])";
    }
}
