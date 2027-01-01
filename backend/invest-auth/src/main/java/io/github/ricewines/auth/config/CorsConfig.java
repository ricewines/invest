// @author 池老师
package io.github.ricewines.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.Arrays;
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

    /// 配置文件追加的允许来源（逗号分隔，默认为空）：用于自建服务器 nginx 部署的前端站点
    @Value("${auth.cors.allowed-origins:}")
    private String extraAllowedOrigins;

    /// 计算生效的来源模式列表：内置白名单 + 配置文件追加项（去重去空白）
    public List<String> effectiveOriginPatterns() {
        // 配置为空时直接返回内置白名单
        if (extraAllowedOrigins == null || extraAllowedOrigins.isBlank()) {
            // 返回内置模式
            return ALLOWED_ORIGIN_PATTERNS;
        }
        // 解析逗号分隔的追加来源，去掉空白与空项
        List<String> extra = Arrays.stream(extraAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        // 复制内置白名单用于合并
        List<String> merged = new ArrayList<>(ALLOWED_ORIGIN_PATTERNS);
        // 追加来源逐项并入（跳过已存在的重复项）
        extra.stream().filter(s -> !merged.contains(s)).forEach(merged::add);
        // 返回不可变合并列表
        return List.copyOf(merged);
    }

    /// 供单元测试注入追加来源（生产环境由 Spring @Value 注入）
    void setExtraAllowedOrigins(String extraAllowedOrigins) {
        // 保存追加来源字符串
        this.extraAllowedOrigins = extraAllowedOrigins;
    }

    /// 构建跨域规则：供 Filter 注册与单元测试复用
    public CorsConfiguration corsConfiguration() {
        // 创建跨域配置对象
        CorsConfiguration config = new CorsConfiguration();
        // 设置允许的来源模式（内置白名单 + 配置追加），支持端口通配
        config.setAllowedOriginPatterns(effectiveOriginPatterns());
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
