// @author 池老师
package io.github.ricewines.sys.controller;

import io.github.ricewines.sys.model.SseFund;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;

/// 行情接口（池老师出品）
@HttpExchange("/market")
public interface MarketController {

    /**
     * 获取上交所 ETF 基金列表（池老师出品）
     *
     * @param refresh  是否强制刷新缓存，默认 false 命中缓存
     * @param category 四大类分类过滤：all/stock/bond/money/commodity，默认 all 全量
     * @return 上交所 ETF 基金列表（含 category/categoryLabel 分类字段）
     */
    @GetExchange("/etf-list")
    List<SseFund> etfFundList(@RequestParam(value = "refresh", required = false, defaultValue = "false") boolean refresh,
                              @RequestParam(value = "category", required = false, defaultValue = "all") String category);
}
