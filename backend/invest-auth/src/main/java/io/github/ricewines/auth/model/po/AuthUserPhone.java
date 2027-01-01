package io.github.ricewines.auth.model.po;

import lombok.Data;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;

/// 手机时态表 PO：一个用户多条版本记录，IS_CURRENT=TRUE 为当前版本，其余为历史
@Data
public class AuthUserPhone {

    public static final Table<Record> TABLE = DSL.table(DSL.name("AUTH_USER_PHONE"));

    public static final Field<Long> ID = DSL.field(DSL.name("ID"), Long.class);
    public static final Field<Long> USER_ID = DSL.field(DSL.name("USER_ID"), Long.class);
    public static final Field<String> PHONE = DSL.field(DSL.name("PHONE"), String.class);
    public static final Field<LocalDateTime> VALID_FROM = DSL.field(DSL.name("VALID_FROM"), LocalDateTime.class);
    public static final Field<LocalDateTime> VALID_TO = DSL.field(DSL.name("VALID_TO"), LocalDateTime.class);
    public static final Field<Boolean> IS_CURRENT = DSL.field(DSL.name("IS_CURRENT"), Boolean.class);
    public static final Field<String> CHANGE_TYPE = DSL.field(DSL.name("CHANGE_TYPE"), String.class);
    public static final Field<LocalDateTime> CREATED_AT = DSL.field(DSL.name("CREATED_AT"), LocalDateTime.class);

    /// 当前版本失效时间的远期哨兵值
    public static final LocalDateTime FOREVER = LocalDateTime.of(9999, 12, 31, 23, 59, 59);

    private Long id;
    private Long userId;
    private String phone;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    private Boolean isCurrent;
    private String changeType;
    private LocalDateTime createdAt;
}
