package io.github.ricewines.auth.model;

import lombok.Data;

import java.io.Serializable;

/// 统一响应封装：code=1 成功，code=0 失败（与 seenings 工程 R 保持一致，便于移植）
@Data
public class R<T> implements Serializable {

    /// 成功状态码
    public static final int SUCCESS = 1;
    /// 失败状态码
    public static final int ERROR = 0;

    private int code;
    private String msg;
    private T data;

    public static <T> R<T> ok(T data) {
        return build(SUCCESS, "成功", data);
    }

    public static <T> R<T> ok(T data, String msg) {
        return build(SUCCESS, msg, data);
    }

    public static <T> R<T> ok() {
        return build(SUCCESS, "成功", null);
    }

    public static <T> R<T> error(String msg) {
        return build(ERROR, msg, null);
    }

    public static <T> R<T> error(int code, String msg) {
        return build(code, msg, null);
    }

    private static <T> R<T> build(int code, String msg, T data) {
        R<T> r = new R<>();
        r.setCode(code);
        r.setMsg(msg);
        r.setData(data);
        return r;
    }
}
