package io.github.ricewines.auth.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// 业务令牌请求头过滤器测试：验证 X-Auth-Token 映射到 Authorization 的行为
class BusinessTokenHeaderFilterTest {

    /// 构造仅支持请求头与属性读写的轻量请求代理，避免引入额外测试依赖
    private HttpServletRequest proxyRequest(Map<String, String> headers) {
        // 保存请求属性用于 OncePerRequestFilter 的已过滤标记
        Map<String, Object> attributes = new HashMap<>();
        // 请求方法分发处理器
        InvocationHandler handler = (proxy, method, args) -> {
            // 按方法名模拟 Servlet 请求行为
            switch (method.getName()) {
                // 读取单个请求头（大小写不敏感）
                case "getHeader":
                    return headers.get(((String) args[0]).toLowerCase(Locale.ROOT));
                // 读取同名请求头集合
                case "getHeaders": {
                    // 取出匹配值并包装为枚举
                    String value = headers.get(((String) args[0]).toLowerCase(Locale.ROOT));
                    // 返回单元素或空枚举
                    return value == null ? java.util.Collections.emptyEnumeration() : java.util.Collections.enumeration(List.of(value));
                }
                // 读取请求属性
                case "getAttribute":
                    return attributes.get((String) args[0]);
                // 写入请求属性
                case "setAttribute":
                    attributes.put((String) args[0], args[1]);
                    return null;
                // 删除请求属性
                case "removeAttribute":
                    attributes.remove((String) args[0]);
                    return null;
                // 读取所有属性名
                case "getAttributeNames":
                    return java.util.Collections.enumeration(new ArrayList<>(attributes.keySet()));
                // 判断是否为异步请求（默认同步处理）
                case "isAsyncStarted":
                    return false;
                // 判断是否为异步派发（默认否）
                case "isAsyncComplete":
                    return false;
                // 其余方法返回 null 即可满足过滤器链
                default:
                    return null;
            }
        };
        // 生成 HttpServletRequest 代理实例
        return (HttpServletRequest) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{HttpServletRequest.class}, handler);
    }

    /// 执行过滤器并捕获下游收到的请求
    private HttpServletRequest runFilter(HttpServletRequest request) throws ServletException, IOException {
        // 捕获下游请求的容器
        final HttpServletRequest[] captured = new HttpServletRequest[1];
        // 自定义过滤链，仅记录请求不继续派发
        FilterChain chain = (req, res) -> captured[0] = (HttpServletRequest) req;
        // 构造空响应代理
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (proxy, method, args) -> null);
        // 调用过滤器
        new BusinessTokenHeaderFilter().doFilter(request, response, chain);
        // 返回下游看到的请求
        return captured[0];
    }

    @Test
    void shouldMapBusinessTokenToAuthorization() throws Exception {
        // 构造带平台旧 Authorization 与业务 X-Auth-Token 的请求头
        Map<String, String> headers = new HashMap<>();
        headers.put("authorization", "Bearer platform-token");
        headers.put("x-auth-token", "Bearer business-token");
        // 执行过滤器
        HttpServletRequest downstream = runFilter(proxyRequest(headers));
        // 下游读取 Authorization 应得到业务令牌
        assertEquals("Bearer business-token", downstream.getHeader(HttpHeaders.AUTHORIZATION));
        // getHeaders 同样返回业务令牌
        List<String> values = new ArrayList<>();
        Enumeration<String> enumeration = downstream.getHeaders(HttpHeaders.AUTHORIZATION);
        // 遍历枚举收集值
        while (enumeration.hasMoreElements()) {
            values.add(enumeration.nextElement());
        }
        // 校验仅返回业务令牌一个值
        assertEquals(List.of("Bearer business-token"), values);
    }

    @Test
    void shouldKeepAuthorizationWhenBusinessHeaderAbsent() throws Exception {
        // 仅携带 Authorization 时保持原值
        Map<String, String> headers = new HashMap<>();
        headers.put("authorization", "Bearer original-token");
        // 执行过滤器
        HttpServletRequest downstream = runFilter(proxyRequest(headers));
        // 下游应看到原始令牌
        assertEquals("Bearer original-token", downstream.getHeader(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void shouldNotInjectWhenBusinessHeaderBlank() throws Exception {
        // 业务头为空白时不应覆盖原 Authorization
        Map<String, String> headers = new HashMap<>();
        headers.put("x-auth-token", "   ");
        // 执行过滤器
        HttpServletRequest downstream = runFilter(proxyRequest(headers));
        // 原始请求没有 Authorization，下游仍为 null
        assertNull(downstream.getHeader(HttpHeaders.AUTHORIZATION));
        // 确认请求确实被继续派发
        assertTrue(downstream != null);
    }
}
