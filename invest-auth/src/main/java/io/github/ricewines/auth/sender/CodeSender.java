package io.github.ricewines.auth.sender;

import io.github.ricewines.auth.constant.enums.VerifyScene;

/// 验证码发送通道（可插拔）
///
/// 新增通道只需实现本接口并注册为 Spring Bean，服务层通过 {@link #supports(VerifyScene)} 自动路由。
/// 便于后续接入阿里云短信、腾讯云短信等，无需改动登录逻辑。
public interface CodeSender {

    /// 该通道负责的验证码场景
    VerifyScene scene();

    /// 是否支持该场景，默认按 scene 精确匹配；dev 通道可覆盖为支持全部
    default boolean supports(VerifyScene target) {
        return scene() == target;
    }

    /// 发送验证码
    ///
    /// @param target 接收目标（邮箱或手机号）
    /// @param code   验证码明文
    void send(String target, String code);
}
