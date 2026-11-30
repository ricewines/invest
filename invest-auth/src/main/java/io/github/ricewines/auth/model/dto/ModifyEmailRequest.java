package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/// 修改邮箱请求
@Data
public class ModifyEmailRequest {

    /// 用户ID
    @NotNull(message = "userId 不能为空")
    private Long userId;

    /// 新邮箱
    @NotBlank(message = "email 不能为空")
    @Email(message = "email 格式不正确")
    private String email;
}
