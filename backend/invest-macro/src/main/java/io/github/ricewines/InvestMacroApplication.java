package io.github.ricewines;

import io.github.ricewines.sys.controller.SseFundController;
import io.github.ricewines.sys.controller.SzseFundController;
import io.github.ricewines.sys.controller.BseEtfClient;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.service.registry.ImportHttpServices;

/// 宏观服务启动类（池老师出品）
///
/// ✅ 增加 group="sse"，这个接口归入 sse 分组，绑定 spring.http.serviceclient.sse
@EnableScheduling
@ImportHttpServices(group = "sse", types = SseFundController.class)
@ImportHttpServices(group = "szse", types = SzseFundController.class)
@ImportHttpServices(group = "bse", types = BseEtfClient.class)
@SpringBootApplication
public class InvestMacroApplication {
    /// 主方法：启动宏观服务
    ///
    /// @param args 命令行参数
    static void main(String[] args) {
        // 启动 Spring Boot 应用上下文
        SpringApplication.run(InvestMacroApplication.class, args);
    }
}
