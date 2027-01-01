// @author 池老师
package io.github.ricewines.sys.model;

/// 月度投资比例推荐视图（池老师出品）：比例均为 0~1 的小数
///
/// @param month          所属月份，格式 yyyy-MM
/// @param bondRatio      债券比例
/// @param stockRatio     股票比例
/// @param currencyRatio  货币比例
/// @param commodityRatio 商品比例
/// @param updatedAt      最近更新时间，格式 yyyy-MM-dd HH:mm:ss
public record InvestRatioMonthlyView(
        String month,
        Double bondRatio,
        Double stockRatio,
        Double currencyRatio,
        Double commodityRatio,
        String updatedAt) {
}
