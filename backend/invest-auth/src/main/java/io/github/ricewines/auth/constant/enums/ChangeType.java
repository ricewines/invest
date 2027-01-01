package io.github.ricewines.auth.constant.enums;

/// 身份版本变更类型：写入时态表每个版本的 CHANGE_TYPE 字段
public enum ChangeType {
    /// 首次绑定
    BIND,
    /// 主动修改（旧版本关闭 + 新版本插入）
    MODIFY,
    /// 旧值释放后被其他用户重新绑定
    REBIND,
    ;
}
