package io.github.ricewines.auth;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/// 统一认证接入配置（业务系统侧）
/// 鉴权方式：本地 JWT 验签（与 invest-auth 共享 secret）+ Redis 黑名单（读 auth 写入的 key）
@Data
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    /// 是否启用鉴权（dev 排障可临时关闭）
    private boolean enabled = true;

    /// 本系统 clientId，必须与令牌中的 clientId 一致（跨系统隔离）
    private String clientId = "invest-accounting";

    /// JWT 签名密钥，必须与 invest-auth 的 auth.jwt.secret 一致
    private String jwtSecret = "invest-auth-dev-secret-change-me-in-prod-2026";

    /// Redis 黑名单 key 前缀（与 invest-auth 的 AuthConstant.TOKEN_BLACKLIST_PREFIX 一致）
    private String blacklistPrefix = "auth:token:blacklist:";

    /// 匿名白名单（相对 context-path，Ant 风格；邮件退订/短信回调等外部调用必须放行）
    private List<String> excludePaths = new ArrayList<>();
}
