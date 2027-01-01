package io.github.ricewines.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/// 发送验证码请求
@Data
public class SendCodeRequest {

    /// 接入系统标识（应用注册表中的 clientId）
    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    /// 验证码场景：EMAIL / PHONE
    @NotBlank(message = "scene 不能为空")
    private String scene;

    /// 接收目标：邮箱地址或手机号
    @NotBlank(message = "target 不能为空")
    private String target;
}
