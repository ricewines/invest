// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.constant.EtfCategory;
import io.github.ricewines.sys.controller.SzseFundController;
import io.github.ricewines.sys.model.SseFund;
import io.github.ricewines.sys.model.SzseReportBlock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/// 深交所 ETF 服务单测（池老师出品）：校验直连 API 解析、四大类分类、Redis 1 天缓存与降级
class SzseEtfServiceTest {

    /// 深交所直连客户端替身
    private SzseFundController szseFundController;
    /// Redis 模板替身
    private StringRedisTemplate redisTemplate;
    /// Redis 值操作替身
    private ValueOperations<String, String> valueOperations;
    /// 待测服务
    private SzseEtfService service;
    /// JSON 序列化器
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        // 初始化替身
        szseFundController = mock(SzseFundController.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        // 绑定 Redis 值操作
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        // 构造待测服务
        service = new SzseEtfService(szseFundController, redisTemplate, objectMapper);
    }

    /// Redis 命中时不应调用深交所直连接口
    @Test
    void shouldReadRedisCacheWithoutApiCall() throws Exception {
        // 构造缓存中的基金列表
        SseFund cached = new SseFund();
        cached.setFundCode("159001");
        cached.setFundAbbr("货币ETF易方达");
        cached.setExchange("SZSE");
        cached.setCategory("money");
        cached.setCategoryLabel("货币");
        // Redis 返回序列化后的 JSON
        when(valueOperations.get(SzseEtfService.CACHE_KEY)).thenReturn(objectMapper.writeValueAsString(List.of(cached)));

        // 读取列表
        List<SseFund> funds = service.fetch(false);
        // 应直接命中 Redis 缓存
        assertEquals(1, funds.size());
        assertEquals("159001", funds.get(0).getFundCode());
        // 不应访问深交所接口
        verifyNoInteractions(szseFundController);
    }

    /// Redis 未命中时应直连 API 分页取数、归类并写 Redis（TTL 1 天）
    @Test
    void shouldFetchFromApiAndCacheRedisOneDay() {
        // Redis 未命中
        when(valueOperations.get(SzseEtfService.CACHE_KEY)).thenReturn(null);
        // 第 1 页：科创债 ETF（债券）+ 黄金 ETF（商品）
        when(szseFundController.etfReport("JSON", "1945", "tab1", 1))
                .thenReturn(List.of(block(2, List.of(
                        row("159110", "科创债ETF万家", "921130", "11,661.10", "万家基金管理有限公司"),
                        row("159934", "黄金ETF易方达", "AU9999", "8,760.25", "易方达基金管理有限公司")
                ))));
        // 第 2 页：货币 ETF
        when(szseFundController.etfReport("JSON", "1945", "tab1", 2))
                .thenReturn(List.of(block(2, List.of(
                        row("159001", "货币ETF易方达", "", "3,216.55", "易方达基金管理有限公司")
                ))));

        // 调用取数
        List<SseFund> funds = service.fetch(false);
        // 应合并两页共 3 只基金
        assertEquals(3, funds.size());
        // 校验 HTML 剥离、交易所标识与四大类分类
        assertEquals("159110", funds.get(0).getFundCode());
        assertEquals("科创债ETF万家", funds.get(0).getFundAbbr());
        assertEquals("SZSE", funds.get(0).getExchange());
        assertEquals(EtfCategory.BOND, funds.get(0).getCategory());
        assertEquals("11,661.10", funds.get(0).getFundScale());
        assertEquals(EtfCategory.COMMODITY, funds.get(1).getCategory());
        assertEquals(EtfCategory.MONEY, funds.get(2).getCategory());
        // 校验写入 Redis 且 TTL 为 1 天
        verify(valueOperations).set(eq(SzseEtfService.CACHE_KEY), anyString(), eq(Duration.ofDays(1)));
    }

    /// 深交所接口异常时应降级返回内存旧缓存
    @Test
    void shouldFallbackToMemoryCacheWhenApiFails() {
        // 首次正常拉取并写入内存缓存
        when(valueOperations.get(SzseEtfService.CACHE_KEY)).thenReturn(null);
        when(szseFundController.etfReport("JSON", "1945", "tab1", 1))
                .thenReturn(List.of(block(1, List.of(row("159001", "货币ETF易方达", "", "100", "易方达")))));
        List<SseFund> cached = service.fetch(false);
        assertEquals(1, cached.size());

        // 强制刷新时直连接口抛出异常
        when(szseFundController.etfReport("JSON", "1945", "tab1", 1))
                .thenThrow(new IllegalStateException("深交所接口不可用"));
        // 降级返回旧缓存
        List<SseFund> fallback = service.fetch(true);
        assertSame(cached, fallback);
    }

    /// Redis 不可用时仍可直连 API 取数并保留内存缓存
    @Test
    void shouldWorkWhenRedisUnavailable() {
        // Redis 读写均抛异常
        when(valueOperations.get(anyString())).thenThrow(new IllegalStateException("Redis 不可用"));
        doThrow(new IllegalStateException("Redis 不可用")).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        // 深交所接口正常
        when(szseFundController.etfReport("JSON", "1945", "tab1", 1))
                .thenReturn(List.of(block(1, List.of(row("159901", "深证100ETF易方达", "399330", "500", "易方达")))));

        // 应成功返回深交所数据
        List<SseFund> funds = service.fetch(false);
        assertEquals(1, funds.size());
        assertEquals("159901", funds.get(0).getFundCode());
        assertEquals(EtfCategory.STOCK, funds.get(0).getCategory());
    }

    /// 构造深交所报表数据块
    private SzseReportBlock block(int pageCount, List<Map<String, String>> rows) {
        // 元数据
        SzseReportBlock.SzseMetadata meta = new SzseReportBlock.SzseMetadata();
        meta.setPageCount(pageCount);
        meta.setPageNo(1);
        meta.setRecordCount(rows.size());
        // 数据块
        SzseReportBlock block = new SzseReportBlock();
        block.setMetadata(meta);
        block.setData(rows);
        return block;
    }

    /// 构造深交所单行数据（字段值带 HTML 标签，模拟真实返回）
    private Map<String, String> row(String code, String abbr, String indexCode, String scale, String company) {
        // 用 Map.of 构造行
        return Map.of(
                "sys_key", "<a href='#'><u>" + code + "</u></a>",
                "kzjcurl", "<a href='#' title='公告'><u>" + abbr + "</u></a> <img src='xxzl.gif'/>",
                "nhzs", indexCode + " ",
                "dqgm", scale,
                "glrmc", company
        );
    }
}
