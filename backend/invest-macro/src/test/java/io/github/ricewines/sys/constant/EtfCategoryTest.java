// @author 池老师
package io.github.ricewines.sys.constant;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// ETF 四大类分类器单测（池老师出品）：校验债券/股票/货币/商品归类与标签
class EtfCategoryTest {

    /// 股票类子类别应全部归入股票
    @Test
    void shouldClassifyStockSubClasses() {
        // 股票类子类别清单
        List<String> stockSubClasses = Arrays.asList("01", "03", "04", "08", "09", "31", "33", "34", "35", "36", "38");
        // 逐项断言归类结果
        stockSubClasses.forEach(sc -> assertEquals(EtfCategory.STOCK, EtfCategory.classify(sc), "子类别 " + sc + " 应归入股票"));
    }

    /// 债券类子类别应全部归入债券
    @Test
    void shouldClassifyBondSubClasses() {
        // 债券类子类别清单
        List<String> bondSubClasses = Arrays.asList("02", "32", "37");
        // 逐项断言归类结果
        bondSubClasses.forEach(sc -> assertEquals(EtfCategory.BOND, EtfCategory.classify(sc), "子类别 " + sc + " 应归入债券"));
    }

    /// 货币子类别 05 应归入货币
    @Test
    void shouldClassifyMoneySubClass() {
        // 货币 ETF 子类别 05
        assertEquals(EtfCategory.MONEY, EtfCategory.classify("05"));
    }

    /// 商品子类别 06（黄金）应归入商品
    @Test
    void shouldClassifyCommoditySubClass() {
        // 黄金 ETF 子类别 06
        assertEquals(EtfCategory.COMMODITY, EtfCategory.classify("06"));
    }

    /// 空值与未知子类别应兜底归入其他
    @Test
    void shouldFallbackToOtherForUnknownSubClass() {
        // 空子类别
        assertEquals(EtfCategory.OTHER, EtfCategory.classify(null));
        // 空白子类别
        assertEquals(EtfCategory.OTHER, EtfCategory.classify("  "));
        // 未登记子类别
        assertEquals(EtfCategory.OTHER, EtfCategory.classify("99"));
    }

    /// 分类中文标签应与代码一一对应
    @Test
    void shouldReturnCategoryLabels() {
        // 五个分类的标签断言
        assertEquals("股票", EtfCategory.label(EtfCategory.STOCK));
        assertEquals("债券", EtfCategory.label(EtfCategory.BOND));
        assertEquals("货币", EtfCategory.label(EtfCategory.MONEY));
        assertEquals("商品", EtfCategory.label(EtfCategory.COMMODITY));
        assertEquals("其他", EtfCategory.label(EtfCategory.OTHER));
        // 未登记分类兜底为其他标签
        assertEquals("其他", EtfCategory.label("unknown"));
    }

    /// 按名称与指数代码分类（深交所等无 subClass 数据源）：四大类应准确命中
    @Test
    void shouldClassifyByNameForSzse() {
        // 债券：科创债/信用债/国开债/地方债
        assertEquals(EtfCategory.BOND, EtfCategory.classifyByName("科创债ETF万家", "921130"));
        assertEquals(EtfCategory.BOND, EtfCategory.classifyByName("国开债ETF博时", "Y00198"));
        // 货币：货币ETF
        assertEquals(EtfCategory.MONEY, EtfCategory.classifyByName("货币ETF易方达", ""));
        // 商品：黄金现货 ETF、豆粕 ETF（含指数代码兜底）
        assertEquals(EtfCategory.COMMODITY, EtfCategory.classifyByName("黄金ETF博时", "AU9999"));
        assertEquals(EtfCategory.COMMODITY, EtfCategory.classifyByName("豆粕ETF华夏", "DCESMFI"));
        // 股票：黄金股 ETF、现金流 ETF 不得误判为商品/货币
        assertEquals(EtfCategory.STOCK, EtfCategory.classifyByName("黄金股ETF工银", "931238"));
        assertEquals(EtfCategory.STOCK, EtfCategory.classifyByName("自由现金流ETF华夏", "CNIFCF"));
        assertEquals(EtfCategory.STOCK, EtfCategory.classifyByName("创业板电池ETF招商", "970081"));
    }

    /// 合法性校验应放行五大分类代码并拒绝未知值
    @Test
    void shouldValidateCategoryCode() {
        // 合法分类代码
        Arrays.asList(EtfCategory.STOCK, EtfCategory.BOND, EtfCategory.MONEY, EtfCategory.COMMODITY, EtfCategory.OTHER)
                .forEach(c -> assertTrue(EtfCategory.isValid(c), "分类 " + c + " 应合法"));
        // 非法分类代码
        assertFalse(EtfCategory.isValid("gold"));
        assertFalse(EtfCategory.isValid(null));
    }
}
