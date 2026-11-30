package io.github.ricewines.auth;

import io.github.ricewines.auth.config.AuthProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/// 统一认证服务启动类
@EnableConfigurationProperties(AuthProperties.class)
@SpringBootApplication
public class AuthApplication {

    static void main(String[] args) {
        SpringApplication.run(AuthApplication.class, args);
    }
}
