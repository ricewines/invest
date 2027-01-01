// @author 池老师
package io.github.ricewines.sys.repository;

import io.github.ricewines.sys.constant.InvestRatioMonthly;
import io.github.ricewines.sys.model.InvestmentStrategy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

/// 月度投资比例推荐仓储（池老师出品）：按用户 + 月份读写，保证月内推荐一致
@Slf4j
@Repository
@RequiredArgsConstructor
public class InvestRatioMonthlyRepository {

    /// jOOQ 执行上下文
    private final DSLContext dslContext;

    /// 月度推荐行数据（内部 DTO）
    ///
    /// @param id             主键 ID
    /// @param strategyJson   AI 生成的原始策略 JSON
    /// @param bondRatio      债券比例
    /// @param stockRatio     股票比例
    /// @param currencyRatio  货币比例
    /// @param commodityRatio 商品比例
    /// @param updatedAt      最近更新时间
    public record MonthlyRow(Long id, String strategyJson, Double bondRatio, Double stockRatio,
                             Double currencyRatio, Double commodityRatio, LocalDateTime updatedAt) {
    }

    /// 查询某用户某月的推荐记录
    ///
    /// @param userId 用户 ID
    /// @param month  月份（yyyy-MM）
    /// @return 命中返回行数据，否则为空
    public Optional<MonthlyRow> find(Long userId, String month) {
        // 按用户与月份唯一键查询
        return dslContext.select(InvestRatioMonthly.ID, InvestRatioMonthly.STRATEGY_JSON,
                        InvestRatioMonthly.BOND_RATIO, InvestRatioMonthly.STOCK_RATIO,
                        InvestRatioMonthly.CURRENCY_RATIO, InvestRatioMonthly.COMMODITY_RATIO,
                        InvestRatioMonthly.UPDATED_AT)
                .from(InvestRatioMonthly.TABLE)
                .where(InvestRatioMonthly.USER_ID.eq(userId))
                .and(InvestRatioMonthly.RATIO_MONTH.eq(month))
                // 映射为行 DTO
                .fetchOptional(r -> new MonthlyRow(
                        r.get(InvestRatioMonthly.ID),
                        r.get(InvestRatioMonthly.STRATEGY_JSON),
                        toDouble(r.get(InvestRatioMonthly.BOND_RATIO)),
                        toDouble(r.get(InvestRatioMonthly.STOCK_RATIO)),
                        toDouble(r.get(InvestRatioMonthly.CURRENCY_RATIO)),
                        toDouble(r.get(InvestRatioMonthly.COMMODITY_RATIO)),
                        r.get(InvestRatioMonthly.UPDATED_AT)));
    }

    /// 保存月度推荐：已存在则更新覆盖，不存在则插入
    ///
    /// @param userId      用户 ID
    /// @param month       月份（yyyy-MM）
    /// @param strategyJson 策略 JSON 字符串
    /// @param strategy    策略对象
    public void upsert(Long userId, String month, String strategyJson, InvestmentStrategy strategy) {
        // 先查现有记录决定插入或更新
        Optional<MonthlyRow> existing = find(userId, month);
        if (existing.isPresent()) {
            // 更新：覆盖 JSON、四类比例与更新时间
            dslContext.update(InvestRatioMonthly.TABLE)
                    .set(InvestRatioMonthly.STRATEGY_JSON, strategyJson)
                    .set(InvestRatioMonthly.BOND_RATIO, toDecimal(strategy.getBondRatio()))
                    .set(InvestRatioMonthly.STOCK_RATIO, toDecimal(strategy.getStockRatio()))
                    .set(InvestRatioMonthly.CURRENCY_RATIO, toDecimal(strategy.getCurrencyRatio()))
                    .set(InvestRatioMonthly.COMMODITY_RATIO, toDecimal(strategy.getCommodityRatio()))
                    .set(InvestRatioMonthly.UPDATED_AT, LocalDateTime.now())
                    .where(InvestRatioMonthly.ID.eq(existing.get().id()))
                    .execute();
            log.info("月度推荐已更新，userId={}, month={}", userId, month);
            return;
        }
        try {
            // 插入新月度记录（ID 由数据库自增生成）
            dslContext.insertInto(InvestRatioMonthly.TABLE)
                    .set(InvestRatioMonthly.USER_ID, userId)
                    .set(InvestRatioMonthly.RATIO_MONTH, month)
                    .set(InvestRatioMonthly.STRATEGY_JSON, strategyJson)
                    .set(InvestRatioMonthly.BOND_RATIO, toDecimal(strategy.getBondRatio()))
                    .set(InvestRatioMonthly.STOCK_RATIO, toDecimal(strategy.getStockRatio()))
                    .set(InvestRatioMonthly.CURRENCY_RATIO, toDecimal(strategy.getCurrencyRatio()))
                    .set(InvestRatioMonthly.COMMODITY_RATIO, toDecimal(strategy.getCommodityRatio()))
                    .set(InvestRatioMonthly.UPDATED_AT, LocalDateTime.now())
                    .execute();
            log.info("月度推荐已插入，userId={}, month={}", userId, month);
        } catch (DataAccessException e) {
            // 并发插入唯一键冲突时降级为更新已有记录，保证最终一致
            log.warn("月度推荐并发插入冲突，转为更新，userId={}, month={}", userId, month);
            // 重新查询冲突记录并更新
            find(userId, month).ifPresent(row -> dslContext.update(InvestRatioMonthly.TABLE)
                    .set(InvestRatioMonthly.STRATEGY_JSON, strategyJson)
                    .set(InvestRatioMonthly.BOND_RATIO, toDecimal(strategy.getBondRatio()))
                    .set(InvestRatioMonthly.STOCK_RATIO, toDecimal(strategy.getStockRatio()))
                    .set(InvestRatioMonthly.CURRENCY_RATIO, toDecimal(strategy.getCurrencyRatio()))
                    .set(InvestRatioMonthly.COMMODITY_RATIO, toDecimal(strategy.getCommodityRatio()))
                    .set(InvestRatioMonthly.UPDATED_AT, LocalDateTime.now())
                    .where(InvestRatioMonthly.ID.eq(row.id()))
                    .execute());
        }
    }

    /// BigDecimal 安全转 Double（空值返回 null）
    private Double toDouble(BigDecimal value) {
        // 空值直接返回 null
        return value == null ? null : value.doubleValue();
    }

    /// Double 安全转 BigDecimal（空值按 0 处理，数据库列非空约束）
    private BigDecimal toDecimal(Double value) {
        // 空值兜底为 0，避免非空列插入失败
        return BigDecimal.valueOf(value == null ? 0D : value);
    }
}
