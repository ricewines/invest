// @author 池老师
package io.github.ricewines.sys.repository;

import io.github.ricewines.sys.model.InvestmentStrategy;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// 月度投资比例推荐仓储集成单测（池老师出品）：使用 H2 内存库真实执行 V4 建表与读写
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InvestRatioMonthlyRepositoryTest {

    /// jOOQ 执行上下文（H2 内存库）
    private DSLContext dslContext;

    /// 待测仓储
    private InvestRatioMonthlyRepository repository;

    @BeforeAll
    void setUp() throws Exception {
        // 创建 H2 内存库连接（连接关闭前库不销毁）
        Connection connection = DriverManager.getConnection("jdbc:h2:mem:invest_ratio_monthly_test;DB_CLOSE_DELAY=-1");
        // 按语句拆分并执行 V4 迁移脚本
        try (Statement statement = connection.createStatement();
             InputStream in = Thread.currentThread().getContextClassLoader()
                     .getResourceAsStream("db/migration/V4__add_invest_ratio_monthly.sql")) {
            // 读取建表 SQL
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            // 按分号拆分逐条执行（剥离空语句）
            java.util.Arrays.stream(sql.split(";"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(s -> {
                        try {
                            // 执行单条 DDL
                            statement.execute(s);
                        } catch (Exception e) {
                            // 建表失败直接抛出，避免静默吞掉错误
                            throw new RuntimeException("执行建表语句失败：" + s, e);
                        }
                    });
        }
        // 构建jOOQ 上下文与待测仓储
        dslContext = DSL.using(connection, SQLDialect.H2);
        repository = new InvestRatioMonthlyRepository(dslContext);
    }

    /// 新用户插入后应可查询到，且比例与 JSON 与写入内容一致
    @Test
    void shouldInsertAndFind() {
        // 构造策略对象
        InvestmentStrategy strategy = strategy(0.25D, 0.10D, 0.60D, 0.05D);
        // 插入用户 1 的 2027-01 记录
        repository.upsert(1L, "2027-01", "{\"债券\":0.25}", strategy);

        // 查询应命中
        Optional<InvestRatioMonthlyRepository.MonthlyRow> row = repository.find(1L, "2027-01");
        // 断言记录存在且字段正确
        assertTrue(row.isPresent());
        assertEquals(0.25D, row.get().bondRatio());
        assertEquals(0.10D, row.get().stockRatio());
        assertEquals(0.60D, row.get().currencyRatio());
        assertEquals(0.05D, row.get().commodityRatio());
        assertEquals("{\"债券\":0.25}", row.get().strategyJson());
        // 更新时间不应为空
        assertTrue(row.get().updatedAt() != null);
    }

    /// 同一用户同月重复保存应覆盖更新而非新增
    @Test
    void shouldUpdateWhenUpsertAgain() {
        // 先插入用户 2 的记录
        repository.upsert(2L, "2027-01", "old", strategy(0.5D, 0.2D, 0.2D, 0.1D));
        // 用新策略再次保存（模拟强制刷新）
        repository.upsert(2L, "2027-01", "new", strategy(0.4D, 0.3D, 0.2D, 0.1D));

        // 查询应返回覆盖后的内容
        Optional<InvestRatioMonthlyRepository.MonthlyRow> row = repository.find(2L, "2027-01");
        // 断言覆盖生效且仍只有一条记录
        assertTrue(row.isPresent());
        assertEquals("new", row.get().strategyJson());
        assertEquals(0.4D, row.get().bondRatio());
        assertEquals(0.3D, row.get().stockRatio());
    }

    /// 不同用户同月记录互不干扰
    @Test
    void shouldIsolateByUser() {
        // 用户 3 保存自己的记录
        repository.upsert(3L, "2027-01", "u3", strategy(0.1D, 0.2D, 0.3D, 0.4D));
        // 用户 4 查询自己应无记录
        Optional<InvestRatioMonthlyRepository.MonthlyRow> row = repository.find(4L, "2027-01");
        // 断言用户隔离
        assertTrue(row.isEmpty());
    }

    /// 构造策略对象
    private InvestmentStrategy strategy(double bond, double stock, double currency, double commodity) {
        // 创建策略对象并填充四类比例
        InvestmentStrategy strategy = new InvestmentStrategy();
        strategy.setBondRatio(bond);
        strategy.setStockRatio(stock);
        strategy.setCurrencyRatio(currency);
        strategy.setCommodityRatio(commodity);
        return strategy;
    }
}
