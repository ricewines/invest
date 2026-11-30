package io.github.ricewines.auth.model.po;

import lombok.Data;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;

/// 统一身份主体表：只存身份 ID 与状态；可变身份属性（邮箱/手机）拆到时态表
@Data
public class AuthUser {

    public static final Table<Record> TABLE = DSL.table(DSL.name("AUTH_USER"));

    public static final Field<Long> USER_ID = DSL.field(DSL.name("USER_ID"), Long.class);
    public static final Field<Integer> STATUS = DSL.field(DSL.name("STATUS"), Integer.class);
    public static final Field<LocalDateTime> CREATED_AT = DSL.field(DSL.name("CREATED_AT"), LocalDateTime.class);
    public static final Field<LocalDateTime> UPDATED_AT = DSL.field(DSL.name("UPDATED_AT"), LocalDateTime.class);

    /// 状态：正常
    public static final int STATUS_NORMAL = 1;
    /// 状态：禁用
    public static final int STATUS_DISABLED = 0;

    private Long userId;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
