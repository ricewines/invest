package io.github.ricewines.auth.controller;

import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.dto.BindEmailRequest;
import io.github.ricewines.auth.model.dto.IdentityVersion;
import io.github.ricewines.auth.model.dto.ModifyEmailRequest;
import io.github.ricewines.auth.model.dto.ModifyPhoneRequest;
import io.github.ricewines.auth.model.dto.SetPasswordRequest;
import io.github.ricewines.auth.service.AuthService;
import io.github.ricewines.auth.service.UserIdentityService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/// 用户身份管理控制器实现（池老师出品）
@RestController
@AllArgsConstructor
public class UserIdentityControllerImpl implements UserIdentityController {

    /// 用户身份服务
    private final UserIdentityService userIdentityService;
    /// 认证服务（用于验证码校验绑定邮箱）
    private final AuthService authService;

    @Override
    public R<Void> bindEmail(@Valid @RequestBody BindEmailRequest request) {
        try {
            // 设置邮箱：必须通过邮箱验证码校验
            authService.bindEmail(request.getUserId(), request.getEmail(), request.getCode());
            return R.ok(null, "邮箱设置成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<Void> setPassword(String authorization, @Valid @RequestBody SetPasswordRequest request) {
        try {
            // 设置 / 修改账号密码：凭访问令牌确认用户身份
            authService.setPassword(authorization, request);
            return R.ok(null, "账号密码设置成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<Void> modifyEmail(@Valid @RequestBody ModifyEmailRequest request) {
        try {
            // 修改邮箱：时态表关闭旧版本并插入新版本
            userIdentityService.modifyEmail(request.getUserId(), request.getEmail());
            return R.ok(null, "邮箱修改成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<Void> modifyPhone(@Valid @RequestBody ModifyPhoneRequest request) {
        try {
            // 修改手机：时态表关闭旧版本并插入新版本
            userIdentityService.modifyPhone(request.getUserId(), request.getPhone());
            return R.ok(null, "手机修改成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<List<IdentityVersion>> history(@RequestParam Long userId) {
        // 查询邮箱 + 手机全部历史版本
        return R.ok(userIdentityService.listHistory(userId));
    }

    @Override
    public R<List<IdentityVersion>> asOf(@RequestParam Long userId,
                                         @RequestParam(required = false) LocalDateTime point) {
        // as-of 回溯任意时间点生效的身份
        return R.ok(userIdentityService.listAsOf(userId, point));
    }
}
