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
        // 默认匿名路径：框架/监控端点 + 外部回调（短信设备、邮件退订链接）
        String[] defaults = {
                "/h2-console/**",
                "/actuator/**",
                "/error",
                "/sys/sms/handle-push",     // 短信硬件推送回调（设备无法携带 token）
                "/sys/sms/forward",         // 旧版短信转发通道
                "/subscribe/**"             // 邮件订阅/退订（邮件内 token 链接，匿名访问）
        };
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(defaults)
                .excludePathPatterns(properties.getExcludePaths().toArray(String[]::new));
    }
}
