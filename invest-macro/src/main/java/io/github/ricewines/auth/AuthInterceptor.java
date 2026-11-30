package io.github.ricewines.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/// 鉴权拦截器：对所有请求校验 Bearer 令牌，白名单路径除外
@Component
@AllArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final TokenVerifier tokenVerifier;
    private final AuthProperties properties;

    public static final String USER_ID_ATTRIBUTE = "auth.userId";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!properties.isEnabled()) {
            return true;
        }
        // CORS 预检直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        try {
            Long userId = tokenVerifier.verify(request.getHeader(HttpHeaders.AUTHORIZATION), properties.getClientId());
            request.setAttribute(USER_ID_ATTRIBUTE, userId);
            return true;
        } catch (TokenVerifier.AuthDeniedException e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            // 手写 JSON，避免依赖 Jackson（accounting 模块无 Jackson）
            String msg = e.getMessage() == null ? "" : e.getMessage().replace("\"", "'").replace("\\", "/");
            response.getWriter().write("{\"code\":0,\"msg\":\"未登录或令牌无效：" + msg + "\",\"data\":null}");
            return false;
        }
    }
}
