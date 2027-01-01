// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.controller.SseFundController;
import io.github.ricewines.sys.model.SseFund;
import io.github.ricewines.sys.model.SseFundPageHelp;
import io.github.ricewines.sys.model.SseFundQueryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/// 行情服务单测（池老师出品）：校验上交所 ETF 列表分页合并、缓存命中、强制刷新与失败降级
class MarketServiceImplTest {

    /// 上交所基金列表远程客户端 Mock
    private SseFundController sseFundController;
    /// 深交所 ETF 服务 Mock
    private SzseEtfService szseEtfService;
    /// 待测行情服务
    private MarketServiceImpl marketService;

    @BeforeEach
    void setUp() {
        // 创建远程客户端替身
        sseFundController = mock(SseFundController.class);
        // 创建深交所服务替身，默认返回空列表（不干扰上交所单测）
        szseEtfService = mock(SzseEtfService.class);
        when(szseEtfService.fetch(anyBoolean())).thenReturn(List.of());
        // 构造待测服务（每次单测独立缓存状态）
        marketService = new MarketServiceImpl(sseFundController, szseEtfService);
    }

    /// 分页结果应完整合并，且重复请求命中缓存不再访问上交所
    @Test
    void shouldMergePagesAndHitCache() {
        // 第 1 页：1 只基金，共 2 页
        when(sseFundController.listFunds(eq(true), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenReturn(response(1, 2, List.of(fund("510010", "治理ETF"))));
        // 第 2 页：1 只基金，共 2 页
        when(sseFundController.listFunds(eq(true), anyInt(), eq(2), anyString(), anyString(), anyString()))
                .thenReturn(response(2, 2, List.of(fund("510020", "超大ETF"))));

        // 首次调用应合并两页数据
        List<SseFund> first = marketService.etfFundList(false, "all");
        assertEquals(2, first.size());
        assertEquals("510010", first.get(0).getFundCode());
        assertEquals("510020", first.get(1).getFundCode());
        // 每个分页各请求一次
        verify(sseFundController, times(2)).listFunds(anyBoolean(), anyInt(), anyInt(), anyString(), anyString(), anyString());

        // 第二次普通请求应命中缓存，不再调用远程接口
        List<SseFund> second = marketService.etfFundList(false, "all");
        assertSame(first, second);
        verify(sseFundController, times(2)).listFunds(anyBoolean(), anyInt(), anyInt(), anyString(), anyString(), anyString());
    }

    /// 强制刷新应重新拉取，不使用旧缓存
    @Test
    void shouldRefreshWhenForced() {
        // 第一次拉取：单页返回旧数据
        when(sseFundController.listFunds(anyBoolean(), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenReturn(response(1, 1, List.of(fund("510010", "治理ETF"))));
        // 预热缓存
        assertEquals(1, marketService.etfFundList(false, "all").size());

        // 第二次外部接口返回新数据（多一只基金）
        when(sseFundController.listFunds(anyBoolean(), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenReturn(response(1, 1, List.of(fund("510010", "治理ETF"), fund("510020", "超大ETF"))));

        // 强制刷新应拿到新数据
        List<SseFund> refreshed = marketService.etfFundList(true, "all");
        assertEquals(2, refreshed.size());
        // 共调用两次（预热 + 强制刷新）
        verify(sseFundController, times(2)).listFunds(anyBoolean(), anyInt(), anyInt(), anyString(), anyString(), anyString());
    }

    /// 刷新失败时应降级返回旧缓存
    @Test
    void shouldFallbackToOldCacheWhenRefreshFails() {
        // 预热缓存：单页返回旧数据
        when(sseFundController.listFunds(anyBoolean(), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenReturn(response(1, 1, List.of(fund("510010", "治理ETF"))));
        List<SseFund> cached = marketService.etfFundList(false, "all");

        // 模拟远程接口异常
        when(sseFundController.listFunds(anyBoolean(), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("上交所接口不可用"));

        // 强制刷新失败应降级返回旧缓存
        List<SseFund> fallback = marketService.etfFundList(true, "all");
        assertSame(cached, fallback);
        assertEquals(1, fallback.size());
    }

    /// 首次拉取失败且无旧缓存时，应抛出异常交给上层处理
    @Test
    void shouldThrowWhenFirstFetchFails() {
        // 模拟远程接口异常
        when(sseFundController.listFunds(anyBoolean(), anyInt(), anyInt(), anyString(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("上交所接口不可用"));

        // 首次拉取直接抛出异常
        assertThrows(IllegalStateException.class, () -> marketService.etfFundList(false, "all"));
    }

    /// 拉取结果应按四大类填充分类信息，且可按分类过滤（池老师出品）
    @Test
    void shouldFillCategoryAndFilterByCategory() {
        // 货币子类 05 与商品子类 06 各返回一只基金
        when(sseFundController.listFunds(anyBoolean(), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenReturn(response(1, 1, List.of(fundWithSubClass("511990", "货币ETF", "05"), fundWithSubClass("518880", "黄金ETF", "06"))));
        // 全量列表应填充分类代码与中文标签
        List<SseFund> all = marketService.etfFundList(false, "all");
        assertEquals("money", all.get(0).getCategory());
        assertEquals("货币", all.get(0).getCategoryLabel());
        assertEquals("commodity", all.get(1).getCategory());
        assertEquals("商品", all.get(1).getCategoryLabel());
        // 按货币分类过滤应只返回货币基金
        List<SseFund> money = marketService.etfFundList(false, "money");
        assertEquals(1, money.size());
        assertEquals("511990", money.get(0).getFundCode());
    }

    /// 上交所与深交所数据应合并返回，并保留交易所标识与四大类分类
    @Test
    void shouldMergeSseAndSzseFunds() {
        // 上交所返回一只股票 ETF
        when(sseFundController.listFunds(anyBoolean(), anyInt(), eq(1), anyString(), anyString(), anyString()))
                .thenReturn(response(1, 1, List.of(fundWithSubClass("510010", "治理ETF", "01"))));
        // 深交所返回一只货币 ETF
        SseFund szse = new SseFund();
        szse.setFundCode("159001");
        szse.setFundAbbr("货币ETF易方达");
        szse.setExchange("SZSE");
        szse.setCategory("money");
        szse.setCategoryLabel("货币");
        when(szseEtfService.fetch(anyBoolean())).thenReturn(List.of(szse));

        // 合并全量应按代码排序并包含两市数据
        List<SseFund> all = marketService.etfFundList(false, "all");
        assertEquals(2, all.size());
        assertEquals("159001", all.get(0).getFundCode());
        assertEquals("SZSE", all.get(0).getExchange());
        assertEquals("510010", all.get(1).getFundCode());
        assertEquals("SSE", all.get(1).getExchange());
        // 按货币分类过滤应只返回深交所货币 ETF
        List<SseFund> money = marketService.etfFundList(false, "money");
        assertEquals(1, money.size());
        assertEquals("159001", money.get(0).getFundCode());
    }

    /// 非法分类参数应直接拒绝
    @Test
    void shouldRejectInvalidCategory() {
        // 未登记分类代码应抛出参数异常
        assertThrows(IllegalArgumentException.class, () -> marketService.etfFundList(false, "unknown"));
    }

    /// 构造上交所基金列表响应
    private SseFundQueryResponse response(int pageNo, int pageCount, List<SseFund> result) {
        // 分页信息
        SseFundPageHelp pageHelp = new SseFundPageHelp();
        pageHelp.setPageNo(pageNo);
        pageHelp.setPageCount(pageCount);
        pageHelp.setTotal(result.size());
        // 响应体
        SseFundQueryResponse response = new SseFundQueryResponse();
        response.setPageHelp(pageHelp);
        response.setResult(result);
        return response;
    }

    /// 构造单只上交所基金
    private SseFund fund(String code, String abbr) {
        // 仅填充单测关心的字段
        SseFund fund = new SseFund();
        fund.setFundCode(code);
        fund.setFundAbbr(abbr);
        return fund;
    }

    /// 构造带子类别的上交所基金
    private SseFund fundWithSubClass(String code, String abbr, String subClass) {
        // 复用基础构造并补充子类别
        SseFund fund = fund(code, abbr);
        fund.setSubClass(subClass);
        return fund;
    }
}
