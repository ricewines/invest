package io.github.ricewines.auth.controller;

import io.github.ricewines.auth.model.R;
import io.github.ricewines.auth.model.po.AuthClient;
import io.github.ricewines.auth.repository.AuthClientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/// 接入应用管理接口
///
/// ⚠️ 生产环境必须对此接口做访问控制（网关白名单 / 管理员鉴权），
/// 否则任何人都能注册应用。当前为内网管理接口，暂不加鉴权。
@RestController
@RequiredArgsConstructor
@RequestMapping("auth/client")
public class ClientController {

    private final AuthClientRepository authClientRepository;

    /// 注册 / 更新接入应用
    @PostMapping("register")
    public R<Void> register(@RequestBody AuthClient client) {
        if (client.getClientId() == null || client.getClientId().isBlank()) {
            return R.error("clientId 不能为空");
        }
        if (client.getStatus() == null) {
            client.setStatus(AuthClient.STATUS_ENABLED);
        }
        LocalDateTime now = LocalDateTime.now();
        client.setCreatedAt(now);
        client.setUpdatedAt(now);
        authClientRepository.insert(client);
        return R.ok(null, "应用注册成功");
    }

    /// 启用 / 禁用应用
    @PostMapping("status")
    public R<Void> status(@RequestParam String clientId, @RequestParam int status) {
        authClientRepository.updateStatus(clientId, status);
        return R.ok(null, "状态更新成功");
    }

    /// 应用列表
    @GetMapping("list")
    public R<List<AuthClient>> list() {
        return R.ok(authClientRepository.list());
    }
}
