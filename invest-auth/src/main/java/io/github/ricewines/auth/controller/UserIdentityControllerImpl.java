package io.github.ricewines.auth.controller;

import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.dto.IdentityVersion;
import io.github.ricewines.auth.model.dto.ModifyEmailRequest;
import io.github.ricewines.auth.model.dto.ModifyPhoneRequest;
import io.github.ricewines.auth.service.UserIdentityService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/// 用户身份管理控制器实现
@RestController
@AllArgsConstructor
public class UserIdentityControllerImpl implements UserIdentityController {

    private final UserIdentityService userIdentityService;

    @Override
    public R<Void> modifyEmail(@Valid @RequestBody ModifyEmailRequest request) {
        try {
            userIdentityService.modifyEmail(request.getUserId(), request.getEmail());
            return R.ok(null, "邮箱修改成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<Void> modifyPhone(@Valid @RequestBody ModifyPhoneRequest request) {
        try {
            userIdentityService.modifyPhone(request.getUserId(), request.getPhone());
            return R.ok(null, "手机修改成功");
        } catch (AuthException e) {
            return R.error(e.getMessage());
        }
    }

    @Override
    public R<List<IdentityVersion>> history(@RequestParam Long userId) {
        return R.ok(userIdentityService.listHistory(userId));
    }

    @Override
    public R<List<IdentityVersion>> asOf(@RequestParam Long userId,
                                         @RequestParam(required = false) LocalDateTime point) {
        return R.ok(userIdentityService.listAsOf(userId, point));
    }
}
