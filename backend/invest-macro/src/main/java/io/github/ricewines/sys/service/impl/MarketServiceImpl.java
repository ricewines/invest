// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.constant.EtfCategory;
import io.github.ricewines.sys.controller.MarketController;
import io.github.ricewines.sys.controller.SseFundController;
import io.github.ricewines.sys.model.SseFund;
import io.github.ricewines.sys.model.SseFundPageHelp;
import io.github.ricewines.sys.model.SseFundQueryResponse;
import io.github.ricewines.sys.service.MarketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/// 行情服务实现：合并上交所与深交所 ETF 基金列表并做内存缓存（池老师出品）
@Slf4j
@Service
@RestController
@RequiredArgsConstructor
public class MarketServiceImpl implements MarketService, MarketController {

    /// 基金类型：00 表示 ETF 基金
    private static final String FUND_TYPE_ETF = "00";
    /// 上交所基金列表查询标识
    private static final String SQL_ID_FUND_LIST = "FUND_LIST";
    /// 每页数量（上交所接口实测支持 500，减少外部请求次数）
    private static final int PAGE_SIZE = 500;
    /// 上交所基金子类别全集（01~38 中的有效子类；05 为货币 ETF，06 为黄金等商品 ETF）
    private static final List<String> SUB_CLASSES = List.of(
            "01", "02", "03", "04", "05", "06", "08", "09",
            "31", "32", "33", "34", "35", "36", "37", "38"
    );
    /// 缓存有效期：30 分钟，避免每次打开行情页都触发多次外部请求
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);
    /// 最大分页数保护，防止外部接口返回异常分页信息导致死循环
    private static final int MAX_PAGES = 20;

    /// 上交所基金列表远程客户端
    private final SseFundController sseFundController;
    /// 深交所 ETF 基本信息服务（直连 API + Redis 1 天缓存）
    private final SzseEtfService szseEtfService;

    /// 内存缓存快照（volatile 保证可见性）
    private volatile CachedEtf cached;

    /// 刷新缓存使用的锁对象
    private final Object refreshLock = new Object();

    @Override
    public List<SseFund> etfFundList(boolean refresh, String category) {
        // 分类参数校验：all 或空表示不过滤，其余必须是合法分类代码
        if (category != null && !category.isBlank() && !"all".equals(category) && !EtfCategory.isValid(category)) {
            // 非法分类直接拒绝，避免静默返回全量造成误解
            throw new IllegalArgumentException("未知的 ETF 分类：" + category);
        }
        // 读取（或刷新）全量列表
        List<SseFund> all = loadFunds(refresh);
        // 分类为空或 all 时直接返回全量（保持引用一致，便于缓存命中判断）
        if (category == null || category.isBlank() || "all".equals(category)) {
            return all;
        }
        // 按四大类过滤（Java 8 Stream）
        return all.stream().filter(f -> category.equals(f.getCategory())).toList();
    }

    /// 读取全量 ETF 列表：优先缓存，必要时刷新并降级返回旧缓存
    private List<SseFund> loadFunds(boolean refresh) {
        // 先读取当前快照，命中且未过期时直接返回，避免加锁
        CachedEtf snapshot = cached;
        if (!refresh && isValid(snapshot)) {
            return snapshot.funds();
        }
        // 未命中或要求强制刷新时，串行执行刷新
        synchronized (refreshLock) {
            snapshot = cached;
            if (!refresh && isValid(snapshot)) {
                return snapshot.funds();
            }
            try {
                // 拉取沪深两市 ETF 基金并合并写入新快照
                List<SseFund> funds = List.copyOf(fetchAllEtfFunds(refresh));
                cached = new CachedEtf(System.currentTimeMillis() + CACHE_TTL.toMillis(), funds);
                return funds;
            } catch (RuntimeException e) {
                // 刷新失败时若存在旧缓存则降级返回旧数据，避免页面不可用
                if (snapshot != null) {
                    log.warn("刷新上交所 ETF 列表失败，降级返回旧缓存，错误：{}", e.getMessage(), e);
                    return snapshot.funds();
                }
                throw e;
            }
        }
    }

    /// 判断缓存快照是否有效
    private boolean isValid(CachedEtf snapshot) {
        return snapshot != null && System.currentTimeMillis() < snapshot.expireAt();
    }

    /// 分页拉取上交所全部 ETF 基金，并合并深交所 ETF 数据
    private List<SseFund> fetchAllEtfFunds(boolean refresh) {
        // 拼接子类别查询参数，如 01,02,03...
        String subClass = String.join(",", SUB_CLASSES);
        // 先请求第一页，获取总页数与首页数据
        SseFundQueryResponse first = sseFundController.listFunds(
                true, PAGE_SIZE, 1, SQL_ID_FUND_LIST, FUND_TYPE_ETF, subClass);
        // 收集结果（可增长的列表，后续页追加）
        List<SseFund> funds = new ArrayList<>(collect(first));
        // 读取分页信息，空保护避免 NPE
        SseFundPageHelp pageHelp = first == null ? null : first.getPageHelp();
        int pageNo = pageHelp == null ? 1 : pageHelp.getPageNo();
        int pageCount = pageHelp == null ? 1 : pageHelp.getPageCount();
        log.info("上交所 ETF 列表首页拉取完成，pageNo={}, pageCount={}, size={}", pageNo, pageCount, funds.size());
        // 循环请求剩余页，最多 MAX_PAGES 页
        while (pageNo < pageCount && pageNo < MAX_PAGES) {
            pageNo++;
            SseFundQueryResponse next = sseFundController.listFunds(
                    true, PAGE_SIZE, pageNo, SQL_ID_FUND_LIST, FUND_TYPE_ETF, subClass);
            // 追加当前页数据
            funds.addAll(collect(next));
            // 以上交所返回的分页信息为准更新页码与总页数
            SseFundPageHelp nextHelp = next == null ? null : next.getPageHelp();
            if (nextHelp != null) {
                pageNo = nextHelp.getPageNo();
                pageCount = nextHelp.getPageCount();
            } else {
                break;
            }
            log.info("上交所 ETF 列表拉取中，pageNo={}, pageCount={}, size={}", pageNo, pageCount, funds.size());
        }
        log.info("上交所 ETF 列表拉取完成，共 {} 只", funds.size());
        // 按四大类（债券/股票/货币/商品）为每只上交所基金填充分类代码与中文标签
        funds.forEach(f -> {
            // 归类到四大类之一
            f.setCategory(EtfCategory.classify(f.getSubClass()));
            // 填充分类中文标签
            f.setCategoryLabel(EtfCategory.label(f.getCategory()));
            // 标记交易所来源
            f.setExchange("SSE");
        });
        // 拉取深交所 ETF 列表（直连 API + Redis 1 天缓存，异常时降级为空列表）
        List<SseFund> szseFunds = szseEtfService.fetch(refresh);
        log.info("深交所 ETF 列表返回 {} 只，开始合并两市数据", szseFunds.size());
        // 合并沪深两市数据：按基金代码去重（保序），再按代码排序便于展示
        return Stream.concat(funds.stream(), szseFunds.stream())
                .filter(Objects::nonNull)
                .filter(f -> f.getFundCode() != null && !f.getFundCode().isBlank())
                .collect(Collectors.toMap(SseFund::getFundCode, Function.identity(), (a, b) -> a, LinkedHashMap::new))
                .values().stream()
                .sorted(Comparator.comparing(SseFund::getFundCode))
                .toList();
    }

    /// 提取单页响应中的基金列表，过滤空值
    private List<SseFund> collect(SseFundQueryResponse response) {
        if (response == null || response.getResult() == null) {
            return List.of();
        }
        return response.getResult().stream().filter(Objects::nonNull).toList();
    }

    /// 缓存快照：到期时间戳 + 基金列表
    private record CachedEtf(long expireAt, List<SseFund> funds) {
    }
}
