package io.github.ricewines.auth.service;

import io.github.ricewines.auth.model.dto.IdentityVersion;

import java.time.LocalDateTime;
import java.util.List;

/// 用户身份管理服务：邮箱 / 手机分开修改，基于时态表保留全部历史版本
public interface UserIdentityService {

    /// 修改邮箱：关闭旧版本 + 插入新版本（校验占用，生成列唯一约束兜底并发）
    void modifyEmail(Long userId, String newEmail);

    /// 修改手机：关闭旧版本 + 插入新版本
    void modifyPhone(Long userId, String newPhone);

    /// 查询用户全部身份版本（邮箱 + 手机的历史链，按生效时间倒序）
    List<IdentityVersion> listHistory(Long userId);

    /// as-of 查询：查看某时间点该用户生效的邮箱与手机
    List<IdentityVersion> listAsOf(Long userId, LocalDateTime point);
}
