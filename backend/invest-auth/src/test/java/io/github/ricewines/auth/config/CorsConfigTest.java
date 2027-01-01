// @author 池老师
package io.github.ricewines.auth.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// 跨域配置单测（池老师出品）：校验 GitHub Pages 与本地开发来源放行规则
class CorsConfigTest {

    /// 待测跨域配置
    private CorsConfiguration cors;

    /// 初始化：从 CorsFilter 中取出实际生效的跨域配置
    @BeforeEach
    void setUp() {
        // 创建跨域配置实例
        CorsConfig config = new CorsConfig();
        // 取得真实生效的跨域规则
        cors = config.corsConfiguration();
        // 校验 CorsFilter Bean 正常构建
        assertNotNull(config.corsFilter());
    }

    /// 允许 GitHub Pages 发布站点来源
    @Test
    void shouldAllowGithubPagesOrigin() {
        // 校验线上 Pages 来源被放行
        assertEquals("https://ricewines.github.io", cors.checkOrigin("https://ricewines.github.io"));
    }

    /// 允许本地 Vite 开发服务来源（IPv4/IPv6/localhost）
    @Test
    void shouldAllowLocalViteOrigins() {
        // 校验 localhost 端口来源
        assertEquals("http://localhost:6014", cors.checkOrigin("http://localhost:6014"));
        // 校验 127.0.0.1 端口来源
        assertEquals("http://127.0.0.1:6015", cors.checkOrigin("http://127.0.0.1:6015"));
        // 校验 IPv6 回环地址来源
        assertEquals("http://[::1]:6015", cors.checkOrigin("http://[::1]:6015"));
    }

    /// 拒绝未知外部来源
    @Test
    void shouldRejectUnknownOrigin() {
        // 校验未登记来源返回 null（即不放行）
        assertNull(cors.checkOrigin("https://evil.example.com"));
    }

    /// 允许 POST 预检与 Authorization 请求头
    @Test
    void shouldAllowPostAndAuthorizationHeader() {
        // 校验包含 POST 与 OPTIONS 方法
        assertTrue(cors.getAllowedMethods().contains("POST"));
        // 校验包含预检方法
        assertTrue(cors.getAllowedMethods().contains("OPTIONS"));
        // 校验允许全部请求头
        assertTrue(cors.getAllowedHeaders().contains("*"));
        // 校验允许携带凭据
        assertTrue(Boolean.TRUE.equals(cors.getAllowCredentials()));
    }

    /// 允许配置文件追加的自建服务器来源（池老师出品）
    @Test
    void shouldAllowConfiguredExtraOrigin() {
        // 创建新的跨域配置实例
        CorsConfig config = new CorsConfig();
        // 模拟 Spring 注入配置追加来源（含首尾空白与重复项，验证清洗逻辑）
        config.setExtraAllowedOrigins(" http://47.102.222.192:7080 , https://ricewines.github.io ,");
        // 取得追加后的跨域规则
        CorsConfiguration merged = config.corsConfiguration();
        // 校验追加的自建服务器来源被放行
        assertEquals("http://47.102.222.192:7080", merged.checkOrigin("http://47.102.222.192:7080"));
        // 校验内置白名单仍然放行
        assertEquals("https://ricewines.github.io", merged.checkOrigin("https://ricewines.github.io"));
        // 校验重复项被去重（内置 4 项 + 追加 1 项）
        assertEquals(5, merged.getAllowedOriginPatterns().size());
        // 校验未知来源依然被拒绝
        assertNull(merged.checkOrigin("https://evil.example.com"));
    }
}
