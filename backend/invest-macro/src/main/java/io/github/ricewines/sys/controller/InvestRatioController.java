package io.github.ricewines.sys.controller;

import io.github.ricewines.sys.model.InvestRatioMonthlyView;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/// 投资比例
@HttpExchange("invest-ratio")
public interface InvestRatioController {

    /**
     * 加仓和调仓
     */
    @GetExchange("position-add-and-adjust")
    void positionAddAndAdjust();

    /**
     * 每月投资比例推荐（池老师出品）：同一用户同一月份内容一致
     *
     * @param refresh 是否强制重新生成并覆盖本月记录
     * @return 月度推荐视图
     */
    @GetExchange("monthly")
    InvestRatioMonthlyView monthlyRecommendation(@RequestParam(value = "refresh", required = false, defaultValue = "false") boolean refresh);
}
