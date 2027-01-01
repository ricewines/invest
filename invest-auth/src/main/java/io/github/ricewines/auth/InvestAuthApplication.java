package io.github.ricewines.auth;

import io.github.ricewines.auth.config.AuthProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/// 统一认证服务启动类（池老师出品）
@EnableConfigurationProperties(AuthProperties.class)
@SpringBootApplication
public class InvestAuthApplication {

    /// 主方法：启动统一认证服务
    static void main(String[] args) {
        // 启动 Spring Boot 应用上下文
        SpringApplication.run(InvestAuthApplication.class, args);
    }
}
