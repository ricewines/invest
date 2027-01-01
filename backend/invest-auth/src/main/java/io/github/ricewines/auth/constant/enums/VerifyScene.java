package io.github.ricewines.auth.constant.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/// 验证码场景：区分邮箱 / 手机
@Getter
@AllArgsConstructor
public enum VerifyScene {
    /// 邮箱验证码
    EMAIL("EMAIL", "邮箱"),
    /// 手机验证码
    PHONE("PHONE", "手机"),
    ;

    private final String code;
    private final String label;

    public static VerifyScene of(String code) {
        for (VerifyScene scene : values()) {
            if (scene.code.equalsIgnoreCase(code)) {
                return scene;
            }
        }
        throw new IllegalArgumentException("不支持的验证码场景：" + code);
    }
}
