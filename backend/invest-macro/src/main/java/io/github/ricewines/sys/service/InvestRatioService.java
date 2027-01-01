package io.github.ricewines.sys.service;

import io.github.ricewines.sys.model.InvestRatioMonthlyView;

/// 投资比例
public interface InvestRatioService {

    /**
     * 加仓和调仓
     */
    void positionAddAndAdjust();

    /**
     * 每月投资比例推荐（池老师出品）：同一用户同一月份仅生成一次并持久化，
     * 月内重复查询返回存储记录，保证推荐内容一致。
     *
     * @param refresh 是否强制重新生成并覆盖本月记录
     * @return 月度推荐视图
     */
    InvestRatioMonthlyView monthlyRecommendation(boolean refresh);
}
