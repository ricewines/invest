package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/// 设置 / 绑定邮箱请求：必须提供邮箱验证码（池老师出品）
@Data
public class BindEmailRequest {

    /// 用户ID
    @NotNull(message = "userId 不能为空")
    private Long userId;

    /// 待绑定邮箱
    @NotBlank(message = "email 不能为空")
    @Email(message = "email 格式不正确")
    private String email;

    /// 邮箱验证码
    @NotBlank(message = "code 不能为空")
    private String code;
}
