// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.model.InvestRatioMonthlyView;
import io.github.ricewines.sys.model.InvestmentStrategy;
import io.github.ricewines.sys.repository.InvestRatioMonthlyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.mail.javamail.JavaMailSender;
import freemarker.template.Configuration;
import org.jooq.DSLContext;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/// 月度投资比例推荐服务单测（池老师出品）：校验月内存储一致、强制刷新覆盖与用户隔离
class InvestRatioMonthlyServiceTest {

    /// 月度推荐仓储 Mock
    private InvestRatioMonthlyRepository repository;
    /// 待测服务（Spy：桩入 generateStrategy 避免真实调用大模型）
    private InvestRatioServiceImpl service;
    /// AI 生成策略桩值
    private InvestmentStrategy strategy;

    /// 用户 ID
    private static final Long USER_ID = 0L;

    @BeforeEach
    void setUp() {
        // 创建仓储替身
        repository = mock(InvestRatioMonthlyRepository.class);
        // 创建待测服务（其余依赖在该单测路径中不被触达，直接传 Mock）
        InvestRatioServiceImpl real = new InvestRatioServiceImpl(
                mock(ApplicationContext.class),
                mock(ChatClient.Builder.class),
                mock(Configuration.class),
                mock(DSLContext.class),
                mock(Environment.class),
                mock(io.github.ricewines.sys.config.InvestConfig.class),
                mock(JavaMailSender.class),
                mock(ObjectMapper.class),
                mock(io.github.ricewines.sys.controller.SseFundController.class),
                repository);
        // 包装为 Spy 以便桩入 generateStrategy
        service = Mockito.spy(real);
        // 构造 AI 生成的策略桩值（四类比例合计 1.00）
        strategy = new InvestmentStrategy();
        // 债券 0.25
        strategy.setBondRatio(0.25D);
        // 股票 0.10
        strategy.setStockRatio(0.10D);
        // 货币 0.60
        strategy.setCurrencyRatio(0.60D);
        // 商品 0.05
        strategy.setCommodityRatio(0.05D);
    }

    /// 本月无存储时应生成并落库，返回内容与生成结果一致
    @Test
    void shouldGenerateAndStoreWhenMissing() {
        // 桩入 AI 生成结果
        doReturn(strategy).when(service).generateStrategy();
        // 第一次查询：本月无记录
        when(repository.find(eq(USER_ID), anyString())).thenReturn(Optional.empty());

        // 调用月度推荐
        InvestRatioMonthlyView view = service.monthlyRecommendation(false);

        // 返回内容与生成策略一致
        assertEquals(0.25D, view.bondRatio());
        assertEquals(0.10D, view.stockRatio());
        assertEquals(0.60D, view.currencyRatio());
        assertEquals(0.05D, view.commodityRatio());
        // 应调用一次落库（JSON 参数用任意匹配，避免依赖序列化工具桩）
        verify(repository, times(1)).upsert(eq(USER_ID), anyString(), any(), eq(strategy));
    }

    /// 本月已有存储时不应再调用生成，直接返回存储内容（月内一致）
    @Test
    void shouldReturnStoredWhenPresent() {
        // 构造已存储行（与生成策略不同，验证读取的是存储值）
        InvestRatioMonthlyRepository.MonthlyRow row = new InvestRatioMonthlyRepository.MonthlyRow(
                1L, "{}", 0.5D, 0.3D, 0.15D, 0.05D, LocalDateTime.of(2027, 1, 1, 8, 0, 0));
        // 查询返回存储行
        when(repository.find(eq(USER_ID), anyString())).thenReturn(Optional.of(row));

        // 调用月度推荐
        InvestRatioMonthlyView view = service.monthlyRecommendation(false);

        // 返回存储内容而非新生成内容
        assertEquals(0.5D, view.bondRatio());
        assertEquals(0.3D, view.stockRatio());
        assertEquals("2027-01-01 08:00:00", view.updatedAt());
        // 不应触发生成与落库
        verify(service, never()).generateStrategy();
        verify(repository, never()).upsert(anyLong(), anyString(), anyString(), any());
    }

    /// 强制刷新时应重新生成并覆盖本月存储
    @Test
    void shouldRegenerateWhenRefreshForced() {
        // 已有存储记录
        InvestRatioMonthlyRepository.MonthlyRow row = new InvestRatioMonthlyRepository.MonthlyRow(
                1L, "{}", 0.5D, 0.3D, 0.15D, 0.05D, LocalDateTime.now());
        // 桩入 AI 生成结果
        doReturn(strategy).when(service).generateStrategy();
        // 强制刷新路径跳过读取，生成落库后回查返回空（走兜底视图）
        when(repository.find(eq(USER_ID), anyString())).thenReturn(Optional.empty());

        // 强制刷新调用
        InvestRatioMonthlyView view = service.monthlyRecommendation(true);

        // 应重新生成一次并落库覆盖（JSON 参数用任意匹配）
        verify(service, times(1)).generateStrategy();
        verify(repository, times(1)).upsert(eq(USER_ID), anyString(), any(), eq(strategy));
        // 返回内容与新生成策略一致
        assertEquals(0.60D, view.currencyRatio());
    }

    /// 不同用户同月互不影响：仓储查询键包含用户 ID
    @Test
    void shouldQueryByUserIdAndMonth() {
        // 查询返回空
        when(repository.find(anyLong(), anyString())).thenReturn(Optional.empty());
        // 桩入生成结果
        doReturn(strategy).when(service).generateStrategy();

        // 调用月度推荐
        service.monthlyRecommendation(false);

        // 仓储读取与落库均按用户 ID 维度执行
        verify(repository, Mockito.atLeastOnce()).find(eq(USER_ID), anyString());
        // 月份格式应为 yyyy-MM
        String month = Mockito.mockingDetails(repository).getInvocations().stream()
                .filter(n -> "find".equals(n.getMethod().getName()))
                .map(n -> (String) n.getArgument(1))
                .findFirst().orElse("");
        // 断言月份为 7 位且第 5 位是连接符
        assertEquals(7, month.length());
        assertEquals('-', month.charAt(4));
    }
}
