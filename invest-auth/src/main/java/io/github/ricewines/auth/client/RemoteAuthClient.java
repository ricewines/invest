package io.github.ricewines.auth.client;

import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.dto.TokenClaims;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/// 远程认证客户端接口：供其他业务系统集成，实现统一鉴权 / 单点登录
///
/// 使用方式（在接入系统启动类上）：
///   @ImportHttpServices(group = "auth", basePackageClasses = RemoteAuthClient.class)
/// 并在配置中声明：
///   spring.http.serviceclient.auth.base-url: http://localhost:6013/invest/auth/api
/// 之后即可注入 RemoteAuthClient 调用 validate() 校验令牌、获取身份。
@HttpExchange("auth")
public interface RemoteAuthClient {

    /// 校验令牌并获取身份
    ///
    /// @param authorization Bearer 令牌
    /// @param clientId      期望的接入系统标识（可选，用于隔离校验）
    @PostExchange("validate")
    R<TokenClaims> validate(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Auth-Client-Id", required = false) String clientId);
}
