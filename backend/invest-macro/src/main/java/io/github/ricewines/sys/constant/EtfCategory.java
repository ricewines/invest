// @author 池老师
package io.github.ricewines.sys.constant;

import java.util.Map;

/// 上交所 ETF 四大类分类（池老师出品）：债券、股票、货币、商品
///
/// <p>依据上交所 FUND_LIST 接口 subClass 子类别与实际基金品种采样归类：</p>
/// <ul>
///   <li>股票：01（规模）、03（宽基）、04、08（沪港深）、09（科创）、31（双创）、33（跨境）、34、35、36、38</li>
///   <li>债券：02（国债/公司债/地债）、32（科创债）、37（短融/转债/政金债）</li>
///   <li>货币：05（货币 ETF，如华宝添益、银华日利）</li>
///   <li>商品：06（黄金 ETF 等商品基金）</li>
/// </ul>
public final class EtfCategory {

    /// 分类代码：股票
    public static final String STOCK = "stock";

    /// 分类代码：债券
    public static final String BOND = "bond";

    /// 分类代码：货币
    public static final String MONEY = "money";

    /// 分类代码：商品
    public static final String COMMODITY = "commodity";

    /// 分类代码：其他（未登记的子类别兜底）
    public static final String OTHER = "other";

    /// 子类别 → 分类代码映射（未登记的子类别由 classify 兜底为其他）
    private static final Map<String, String> SUB_CLASS_CATEGORY = Map.ofEntries(
            // 股票类子类别
            Map.entry("01", STOCK), Map.entry("03", STOCK), Map.entry("04", STOCK),
            Map.entry("08", STOCK), Map.entry("09", STOCK), Map.entry("31", STOCK),
            Map.entry("33", STOCK), Map.entry("34", STOCK), Map.entry("35", STOCK),
            Map.entry("36", STOCK), Map.entry("38", STOCK),
            // 债券类子类别
            Map.entry("02", BOND), Map.entry("32", BOND), Map.entry("37", BOND),
            // 货币类子类别
            Map.entry("05", MONEY),
            // 商品类子类别（黄金）
            Map.entry("06", COMMODITY)
    );

    /// 分类代码 → 中文标签
    private static final Map<String, String> CATEGORY_LABEL = Map.of(
            STOCK, "股票", BOND, "债券", MONEY, "货币", COMMODITY, "商品", OTHER, "其他"
    );

    /// 工具类禁止实例化
    private EtfCategory() {
    }

    /// 按上交所子类别归类到四大类之一（未知子类归入其他）
    ///
    /// @param subClass 上交所子类别代码，如 01/02/05/06
    /// @return 分类代码 stock/bond/money/commodity/other
    public static String classify(String subClass) {
        // 空子类别直接归入其他
        if (subClass == null || subClass.isBlank()) {
            return OTHER;
        }
        // 按映射取分类，未登记的子类别兜底为其他
        return SUB_CLASS_CATEGORY.getOrDefault(subClass.trim(), OTHER);
    }

    /// 取分类中文标签（未知分类兜底为其他）
    ///
    /// @param category 分类代码
    /// @return 中文标签，如 股票/债券/货币/商品/其他
    public static String label(String category) {
        // 未登记分类兜底为其他标签
        return CATEGORY_LABEL.getOrDefault(category, CATEGORY_LABEL.get(OTHER));
    }

    /// 校验是否为合法的分类代码（供接口参数校验）
    ///
    /// @param category 分类代码
    /// @return 合法返回 true
    public static boolean isValid(String category) {
        // 分类代码在标签映射中即为合法
        return category != null && CATEGORY_LABEL.containsKey(category);
    }
}
