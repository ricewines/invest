// @author 池老师
package io.github.ricewines.sys.constant;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.table;

/// 月度投资比例推荐表字段常量（池老师出品）
public class InvestRatioMonthly {

    /// 表对象
    public static final org.jooq.Table<org.jooq.Record> TABLE = table("INVEST_RATIO_MONTHLY");

    /// 主键 ID
    public static final org.jooq.Field<Long> ID = field(name("INVEST_RATIO_MONTHLY", "ID"), Long.class);

    /// 用户 ID
    public static final org.jooq.Field<Long> USER_ID = field(name("INVEST_RATIO_MONTHLY", "USER_ID"), Long.class);

    /// 所属月份（yyyy-MM；MONTH 为 H2 保留字，列名用 RATIO_MONTH）
    public static final org.jooq.Field<String> RATIO_MONTH = field(name("INVEST_RATIO_MONTHLY", "RATIO_MONTH"), String.class);

    /// AI 生成的原始策略 JSON
    public static final org.jooq.Field<String> STRATEGY_JSON = field(name("INVEST_RATIO_MONTHLY", "STRATEGY_JSON"), String.class);

    /// 债券比例
    public static final org.jooq.Field<BigDecimal> BOND_RATIO = field(name("INVEST_RATIO_MONTHLY", "BOND_RATIO"), BigDecimal.class);

    /// 股票比例
    public static final org.jooq.Field<BigDecimal> STOCK_RATIO = field(name("INVEST_RATIO_MONTHLY", "STOCK_RATIO"), BigDecimal.class);

    /// 货币比例
    public static final org.jooq.Field<BigDecimal> CURRENCY_RATIO = field(name("INVEST_RATIO_MONTHLY", "CURRENCY_RATIO"), BigDecimal.class);

    /// 商品比例
    public static final org.jooq.Field<BigDecimal> COMMODITY_RATIO = field(name("INVEST_RATIO_MONTHLY", "COMMODITY_RATIO"), BigDecimal.class);

    /// 首次生成时间
    public static final org.jooq.Field<LocalDateTime> CREATED_AT = field(name("INVEST_RATIO_MONTHLY", "CREATED_AT"), LocalDateTime.class);

    /// 最近更新时间
    public static final org.jooq.Field<LocalDateTime> UPDATED_AT = field(name("INVEST_RATIO_MONTHLY", "UPDATED_AT"), LocalDateTime.class);
}
