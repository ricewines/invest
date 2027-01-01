package io.github;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/// 投资核算服务启动类（池老师出品）
@SpringBootApplication
public class InvestAccountingApplication {

    /// 主方法：启动投资核算服务
    public static void main(String[] args) {
        // 启动 Spring Boot 应用上下文
        SpringApplication.run(InvestAccountingApplication.class, args);
    }

}
