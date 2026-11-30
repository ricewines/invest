package io.github.ricewines.auth.controller;

import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.dto.IdentityVersion;
import io.github.ricewines.auth.model.dto.ModifyEmailRequest;
import io.github.ricewines.auth.model.dto.ModifyPhoneRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.bind.annotation.RequestBody;

import java.time.LocalDateTime;
import java.util.List;

/// 用户身份管理接口：邮箱 / 手机分开修改，时态表自身保留全部历史版本
@HttpExchange("auth/user")
public interface UserIdentityController {

    /// 修改邮箱（关闭旧版本 + 插入新版本）
    @PostExchange("modify-email")
    R<Void> modifyEmail(@Valid @RequestBody ModifyEmailRequest request);

    /// 修改手机（关闭旧版本 + 插入新版本）
    @PostExchange("modify-phone")
    R<Void> modifyPhone(@Valid @RequestBody ModifyPhoneRequest request);

    /// 全部身份版本（邮箱 + 手机历史链，按生效时间倒序）
    @GetExchange("identity-history")
    R<List<IdentityVersion>> history(@RequestParam Long userId);

    /// as-of 查询：某时间点用户生效的邮箱与手机；point 为空表示当前
    @GetExchange("identity-as-of")
    R<List<IdentityVersion>> asOf(@RequestParam Long userId,
                                  @RequestParam(required = false) LocalDateTime point);
}
