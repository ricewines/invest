package io.github.ricewines.auth.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/// 业务令牌请求头过滤器：发布平台网关会覆盖 Authorization 头，业务令牌改由 X-Auth-Token 透传。
/// 当 X-Auth-Token 存在时，将其映射为 Authorization，使现有控制器与鉴权代码无需改动。
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BusinessTokenHeaderFilter extends OncePerRequestFilter {

    /// 业务令牌请求头名称（位于发布网关白名单内，不会被平台覆盖）
    public static final String HEADER_NAME = "X-Auth-Token";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        // 读取业务令牌头
        String businessToken = request.getHeader(HEADER_NAME);
        // 未携带业务令牌时保持原始请求不变
        if (businessToken == null || businessToken.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        // 用包装请求把 Authorization 替换为业务令牌，兼容 @RequestHeader 与拦截器读取
        HttpServletRequestWrapper wrapper = new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                // 查询 Authorization 时返回业务令牌
                if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)) {
                    return businessToken;
                }
                // 其余请求头按原逻辑返回
                return super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                // 查询 Authorization 时返回单元素枚举，覆盖平台注入的旧值
                if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)) {
                    return Collections.enumeration(List.of(businessToken));
                }
                // 其余请求头按原逻辑返回
                return super.getHeaders(name);
            }
        };
        // 继续执行后续过滤链
        filterChain.doFilter(wrapper, response);
    }
}
