// @author 池老师
package io.github.ricewines.sys.service;

import io.github.ricewines.sys.model.SseFund;

import java.util.List;

/// 行情服务（池老师出品）
public interface MarketService {

    /**
     * 获取上交所 ETF 基金列表（池老师出品）
     *
     * @param refresh 是否强制刷新缓存
     * @return ETF 基金列表
     */
    List<SseFund> etfFundList(boolean refresh);
}
