package io.github.ricewines.auth.constant.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// 身份字段类型：区分邮箱 / 手机（时态表版本链中的字段标识）
@Getter
@RequiredArgsConstructor
public enum IdentityField {
    /// 邮箱
    EMAIL("邮箱"),
    /// 手机
    PHONE("手机号"),
    ;

    private final String label;
}
