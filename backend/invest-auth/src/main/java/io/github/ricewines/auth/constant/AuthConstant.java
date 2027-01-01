package io.github.ricewines.auth.constant;

/// 认证中心常量
public final class AuthConstant {

    private AuthConstant() {
    }

    /// 验证码 Redis key 前缀：auth:code:{ticket}
    public static final String CODE_KEY_PREFIX = "auth:code:";

    /// 发送频率限制 key 前缀：auth:send:limit:{scene}:{target}
    public static final String SEND_LIMIT_KEY_PREFIX = "auth:send:limit:";

    /// 验证码校验失败次数 key 前缀：auth:verify:fail:{ticket}
    public static final String VERIFY_FAIL_KEY_PREFIX = "auth:verify:fail:";

    /// token 黑名单 key 前缀：auth:token:blacklist:{jti}
    public static final String TOKEN_BLACKLIST_PREFIX = "auth:token:blacklist:";

    /// 客户端请求头：接入系统标识
    public static final String CLIENT_ID_HEADER = "X-Auth-Client-Id";

    /// 默认验证码有效期（秒）
    public static final int CODE_TTL_SECONDS = 300;

    /// 默认发送间隔（秒）
    public static final int SEND_INTERVAL_SECONDS = 60;

    /// 验证码最大尝试次数
    public static final int MAX_VERIFY_ATTEMPTS = 5;

    /// 开发模式固定验证码
    public static final String DEV_FIXED_CODE = "123456";

    /// 账号密码最小长度
    public static final int PASSWORD_MIN_LENGTH = 8;

    /// 账号密码最大长度
    public static final int PASSWORD_MAX_LENGTH = 64;

    /// JWT payload 键
    public static final String PAYLOAD_USER_ID = "userId";
    public static final String PAYLOAD_CLIENT_ID = "clientId";
    public static final String PAYLOAD_TOKEN_TYPE = "tokenType";
    public static final String PAYLOAD_JTI = "jti";
}
