package io.github.ricewines.auth;

import lombok.AllArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/// 注册鉴权拦截器与匿名白名单
@Configuration
@AllArgsConstructor
@EnableConfigurationProperties(AuthProperties.class)
public class AuthWebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final AuthProperties properties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 默认匿名路径：框架/监控端点（本模块无外部回调接口）
        String[] defaults = {
                "/h2-console/**",
                "/actuator/**",
                "/error"
        };
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(defaults)
                .excludePathPatterns(properties.getExcludePaths().toArray(String[]::new));
    }
}
