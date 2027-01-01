// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.constant.EtfCategory;
import io.github.ricewines.sys.controller.SzseFundController;
import io.github.ricewines.sys.model.SseFund;
import io.github.ricewines.sys.model.SzseReportBlock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/// 深交所 ETF 基本信息服务（池老师出品）
///
/// <p>优先直连深交所 ShowReport/data JSON API 取数，基本信息缓存到 Redis（1 天有效期）；
/// Redis 不可用时降级为内存缓存，接口异常时降级返回内存旧数据，保证行情页整体可用。</p>
@Slf4j
@Service
@RequiredArgsConstructor
public class SzseEtfService {

    /// 深交所 ETF 列表报表目录（对应 etfList/index.html）
    private static final String CATALOG_ID = "1945";
    /// 深交所 ETF 列表报表页签
    private static final String TAB_KEY = "tab1";
    /// 响应格式：JSON 直连
    private static final String SHOW_TYPE = "JSON";
    /// 交易所标识
    public static final String EXCHANGE = "SZSE";
    /// Redis 基本信息缓存键
    public static final String CACHE_KEY = "invest:etf:szse:basic";
    /// 基本信息缓存有效期：1 天
    private static final Duration CACHE_TTL = Duration.ofDays(1);
    /// 最大分页数保护，防止远端异常分页信息导致死循环
    private static final int MAX_PAGES = 120;
    /// 用于剥离深交所返回单元格中的 HTML 标签
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");

    /// 深交所直连 API 客户端
    private final SzseFundController szseFundController;
    /// Redis 模板（缓存基本信息）
    private final StringRedisTemplate redisTemplate;
    /// JSON 序列化器
    private final ObjectMapper objectMapper;

    /// 内存兜底缓存快照（Redis 异常或远端接口异常时使用）
    private volatile CachedSzse cached;

    /// 读取深交所 ETF 列表：默认命中 Redis 1 天缓存，refresh=true 强制直连刷新
    ///
    /// @param refresh 是否强制刷新 Redis 缓存
    /// @return 深交所 ETF 列表（含四大类分类与交易所标识），异常时降级返回旧数据或空列表
    public List<SseFund> fetch(boolean refresh) {
        // 非强制刷新时优先读取 Redis 缓存
        if (!refresh) {
            // 先查 Redis 1 天缓存，命中直接返回
            List<SseFund> redisHit = readRedis();
            if (redisHit != null) {
                return redisHit;
            }
            // Redis 未命中或不可用时检查内存兜底缓存
            CachedSzse snapshot = cached;
            if (isValid(snapshot)) {
                return snapshot.funds();
            }
        }
        try {
            // 直连深交所 JSON API 拉取全量基本信息并归类
            List<SseFund> funds = fetchAllFromApi();
            // 写入 Redis（1 天有效期），失败不影响本次返回
            writeRedis(funds);
            // 同步写入内存兜底缓存
            cached = new CachedSzse(System.currentTimeMillis() + CACHE_TTL.toMillis(), funds);
            return funds;
        } catch (RuntimeException e) {
            // 远端接口异常：降级返回内存旧缓存，避免影响上交所数据展示
            CachedSzse snapshot = cached;
            if (isValid(snapshot)) {
                log.warn("直连深交所 ETF 接口失败，降级返回内存缓存，错误：{}", e.getMessage(), e);
                return snapshot.funds();
            }
            // 最后尝试读取 Redis 旧数据（理论上未过期，仅防极端并发）
            List<SseFund> redisHit = readRedis();
            if (redisHit != null) {
                log.warn("直连深交所 ETF 接口失败，降级返回 Redis 缓存，错误：{}", e.getMessage(), e);
                return redisHit;
            }
            log.warn("直连深交所 ETF 接口失败且无可用缓存，本次返回空列表，错误：{}", e.getMessage(), e);
            return List.of();
        }
    }

    /// 读取 Redis 缓存，为空或异常时返回 null
    private List<SseFund> readRedis() {
        try {
            // 读取缓存字符串
            String json = redisTemplate.opsForValue().get(CACHE_KEY);
            // 空值直接视为未命中
            if (json == null || json.isBlank()) {
                return null;
            }
            // 反序列化为基金列表
            return objectMapper.readerForListOf(SseFund.class).readValue(json);
        } catch (Exception e) {
            // Redis 不可用或缓存损坏时降级，不阻断取数
            log.warn("读取深交所 ETF Redis 缓存失败，将直连接口取数，错误：{}", e.getMessage());
            return null;
        }
    }

    /// 写入 Redis 缓存（1 天有效期），异常仅记日志
    private void writeRedis(List<SseFund> funds) {
        try {
            // 序列化基金列表并写入 Redis，TTL 1 天
            String json = objectMapper.writeValueAsString(funds);
            redisTemplate.opsForValue().set(CACHE_KEY, json, CACHE_TTL);
        } catch (Exception e) {
            // Redis 不可用时保留内存兜底缓存
            log.warn("写入深交所 ETF Redis 缓存失败，已降级为内存缓存，错误：{}", e.getMessage());
        }
    }

    /// 分页直连深交所 API 拉取全部 ETF 并 classified
    private List<SseFund> fetchAllFromApi() {
        // 请求首页，取得总页数与首页数据
        List<SzseReportBlock> firstBlock = szseFundController.etfReport(SHOW_TYPE, CATALOG_ID, TAB_KEY, 1);
        // 提取首页数据块（空保护）
        SzseReportBlock first = firstBlock == null ? null : firstBlock.stream().filter(Objects::nonNull).findFirst().orElse(null);
        SzseReportBlock.SzseMetadata meta = first == null ? null : first.getMetadata();
        // 按代码去重保序收集
        Map<String, SseFund> byCode = new LinkedHashMap<>();
        appendRows(byCode, first == null ? null : first.getData());
        // 总页数默认 1，最多拉取 MAX_PAGES 页
        int pageCount = meta == null ? 1 : Math.max(1, meta.getPageCount());
        int targetPages = Math.min(pageCount, MAX_PAGES);
        log.info("深交所 ETF 首页拉取完成，pageCount={}, targetPages={}, size={}", pageCount, targetPages, byCode.size());
        // 逐页拉取剩余数据
        for (int pageNo = 2; pageNo <= targetPages; pageNo++) {
            // 拉取当前页
            List<SzseReportBlock> block = szseFundController.etfReport(SHOW_TYPE, CATALOG_ID, TAB_KEY, pageNo);
            // 提取数据块并追加行
            SzseReportBlock current = block == null ? null : block.stream().filter(Objects::nonNull).findFirst().orElse(null);
            appendRows(byCode, current == null ? null : current.getData());
        }
        // 转换为有序列表并填充分类信息
        List<SseFund> funds = new ArrayList<>(byCode.values());
        funds.forEach(f -> {
            // 按简称与跟踪指数代码归入四大类
            f.setCategory(EtfCategory.classifyByName(f.getFundAbbr(), f.getIndexCode()));
            // 填充中文分类标签
            f.setCategoryLabel(EtfCategory.label(f.getCategory()));
        });
        log.info("深交所 ETF 列表拉取完成，共 {} 只", funds.size());
        return funds;
    }

    /// 将深交所报表行转换为统一基金模型，按代码去重
    private void appendRows(Map<String, SseFund> byCode, List<Map<String, String>> rows) {
        // 空行直接返回
        if (rows == null || rows.isEmpty()) {
            return;
        }
        // 逐行转换（Java 8 Stream）
        rows.stream().filter(Objects::nonNull).forEach(row -> {
            // 证券代码在 sys_key 列，剥离 HTML 后得到 6 位代码
            String code = clean(row.get("sys_key"));
            // 证券简称在 kzjcurl 列，剥离 HTML 与链接文本后得到基金简称
            String abbr = clean(row.get("kzjcurl"));
            // 过滤空代码或非 6 位数字代码
            if (!code.matches("\\d{6}") || abbr.isEmpty()) {
                return;
            }
            // 构造统一基金对象
            SseFund fund = new SseFund();
            fund.setFundCode(code);
            fund.setFundAbbr(abbr);
            fund.setExchange(EXCHANGE);
            // 拟合指数代码（nhzs），如 AU9999 / 932160
            fund.setIndexCode(clean(row.get("nhzs")));
            // 基金管理人（glrmc）
            fund.setCompanyName(clean(row.get("glrmc")));
            // 当前规模/万份（dqgm）
            fund.setFundScale(clean(row.get("dqgm")));
            // 按代码去重，保留首次出现的记录
            byCode.putIfAbsent(code, fund);
        });
    }

    /// 剥离单元格中的 HTML 标签与首尾空白
    private String clean(String raw) {
        // 空值返回空串
        if (raw == null) {
            return "";
        }
        // 去除 HTML 标签并修剪空白
        return HTML_TAG.matcher(raw).replaceAll("").trim();
    }

    /// 判断内存兜底缓存是否有效
    private boolean isValid(CachedSzse snapshot) {
        return snapshot != null && System.currentTimeMillis() < snapshot.expireAt();
    }

    /// 内存兜底缓存快照
    private record CachedSzse(long expireAt, List<SseFund> funds) {
    }
}
