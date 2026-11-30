package io.github.ricewines.auth.model.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/// 身份版本视图：合并邮箱/手机两张时态表的版本记录，供历史查询与 as-of 回溯展示
@Data
@Builder
public class IdentityVersion {

    /// 字段类型：EMAIL / PHONE
    private String fieldType;
    /// 当时的值（邮箱或手机号）
    private String value;
    /// 版本生效时间（含）
    private LocalDateTime validFrom;
    /// 版本失效时间（不含）
    private LocalDateTime validTo;
    /// 是否当前版本
    private Boolean isCurrent;
    /// 变更类型：BIND / MODIFY / REBIND
    private String changeType;
}
