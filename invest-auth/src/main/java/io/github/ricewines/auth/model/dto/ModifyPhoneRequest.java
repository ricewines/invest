package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/// 修改手机请求
@Data
public class ModifyPhoneRequest {

    /// 用户ID
    @NotNull(message = "userId 不能为空")
    private Long userId;

    /// 新手机号
    @NotBlank(message = "phone 不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "phone 格式不正确")
    private String phone;
}
