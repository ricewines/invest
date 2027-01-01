// @author 池老师
package io.github.ricewines.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/// 跨域配置（池老师出品）：允许 GitHub Pages 静态站点与本地开发端口直连认证接口
@Configuration
public class CorsConfig {

    /// 允许的前端来源模式：线上 Pages 站点与本地 Vite 端口（IPv4/IPv6/localhost）
    public static final List<String> ALLOWED_ORIGIN_PATTERNS = List.of(
            "https://ricewines.github.io",
            "http://localhost:*",
            "http://127.0.0.1:*",
            "http://[::1]:*"
    );

    /// 构建跨域规则：供 Filter 注册与单元测试复用
    public CorsConfiguration corsConfiguration() {
        // 创建跨域配置对象
        CorsConfiguration config = new CorsConfiguration();
        // 设置允许的来源模式，支持端口通配
        config.setAllowedOriginPatterns(ALLOWED_ORIGIN_PATTERNS);
        // 允许常用 HTTP 方法，包含预检 OPTIONS
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        // 允许全部请求头，覆盖 Authorization 与 Content-Type
        config.setAllowedHeaders(List.of("*"));
        // 允许携带凭据头（Authorization Bearer Token）
        config.setAllowCredentials(true);
        // 预检结果缓存一小时，减少重复 OPTIONS 请求
        config.setMaxAge(3600L);
        // 返回构建好的跨域配置
        return config;
    }

    /// 构建 CorsFilter：以 Servlet Filter 优先处理 OPTIONS 预检，避免被鉴权拦截器拦截
    @Bean
    public CorsFilter corsFilter() {
        // 创建基于 URL 路径的跨域配置源
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // 对所有接口路径应用上述跨域规则
        source.registerCorsConfiguration("/**", corsConfiguration());
        // 返回 CorsFilter Bean 供 Servlet 容器注册
        return new CorsFilter(source);
    }
}
