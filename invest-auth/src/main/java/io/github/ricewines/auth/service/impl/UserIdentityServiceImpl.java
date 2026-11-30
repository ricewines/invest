package io.github.ricewines.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.constant.enums.ChangeType;
import io.github.ricewines.auth.constant.enums.IdentityField;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.model.dto.IdentityVersion;
import io.github.ricewines.auth.model.po.AuthUserEmail;
import io.github.ricewines.auth.model.po.AuthUserPhone;
import io.github.ricewines.auth.repository.AuthUserEmailRepository;
import io.github.ricewines.auth.repository.AuthUserPhoneRepository;
import io.github.ricewines.auth.repository.AuthUserRepository;
import io.github.ricewines.auth.service.UserIdentityService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/// 用户身份管理服务实现（时态表 SCD Type 2）
/// 修改 = 关闭旧版本（IS_CURRENT=false, VALID_TO=now）+ 插入新版本；
/// 旧值不删除，历史留在同一张表，唯一约束只作用于当前版本。
@Slf4j
@Service
@AllArgsConstructor
public class UserIdentityServiceImpl implements UserIdentityService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^1[3-9]\\d{9}$");

    private final AuthUserRepository authUserRepository;
    private final AuthUserEmailRepository emailRepository;
    private final AuthUserPhoneRepository phoneRepository;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void modifyEmail(Long userId, String newEmail) {
        modify(userId, IdentityField.EMAIL, newEmail, EMAIL_PATTERN);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void modifyPhone(Long userId, String newPhone) {
        modify(userId, IdentityField.PHONE, newPhone, PHONE_PATTERN);
    }

    @Override
    public List<IdentityVersion> listHistory(Long userId) {
        requireUser(userId);
        List<IdentityVersion> versions = new ArrayList<>();
        for (AuthUserEmail e : emailRepository.listVersions(userId)) {
            versions.add(toVersion(IdentityField.EMAIL.name(), e.getEmail(), e.getValidFrom(),
                    e.getValidTo(), e.getIsCurrent(), e.getChangeType()));
        }
        for (AuthUserPhone p : phoneRepository.listVersions(userId)) {
            versions.add(toVersion(IdentityField.PHONE.name(), p.getPhone(), p.getValidFrom(),
                    p.getValidTo(), p.getIsCurrent(), p.getChangeType()));
        }
        versions.sort(Comparator.comparing(IdentityVersion::getValidFrom,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return versions;
    }

    @Override
    public List<IdentityVersion> listAsOf(Long userId, LocalDateTime point) {
        requireUser(userId);
        LocalDateTime at = point == null ? LocalDateTime.now() : point;
        List<IdentityVersion> result = new ArrayList<>();
        emailRepository.findCurrentByUserId(userId)
                .filter(v -> v.getValidFrom().isBefore(at))
                .ifPresent(v -> result.add(toVersion(IdentityField.EMAIL.name(), v.getEmail(),
                        v.getValidFrom(), v.getValidTo(), true, v.getChangeType())));
        phoneRepository.findCurrentByUserId(userId)
                .filter(v -> v.getValidFrom().isBefore(at))
                .ifPresent(v -> result.add(toVersion(IdentityField.PHONE.name(), v.getPhone(),
                        v.getValidFrom(), v.getValidTo(), true, v.getChangeType())));
        return result;
    }

    /// 统一时态修改逻辑
    private void modify(Long userId, IdentityField field, String newValue, Pattern pattern) {
        if (userId == null) {
            throw new AuthException("userId 不能为空");
        }
        if (StrUtil.isBlank(newValue) || !pattern.matcher(newValue).matches()) {
            throw new AuthException(field.name().toLowerCase() + " 格式不正确：" + newValue);
        }
        requireUser(userId);

        LocalDateTime now = LocalDateTime.now();
        boolean isEmail = field == IdentityField.EMAIL;

        // 1. 取当前版本（旧值）；值相同则无需修改
        String oldValue = isEmail
                ? emailRepository.findCurrentByUserId(userId).map(AuthUserEmail::getEmail).orElse(null)
                : phoneRepository.findCurrentByUserId(userId).map(AuthUserPhone::getPhone).orElse(null);
        if (newValue.equals(oldValue)) {
            log.info("用户 {} 的 {} 未变化，跳过修改", userId, field.name());
            return;
        }

        // 2. 新值不能被其他用户的当前版本占用（生成列唯一约束做最终兜底）
        boolean occupied = isEmail
                ? emailRepository.findCurrentByEmail(newValue).map(v -> !v.getUserId().equals(userId)).orElse(false)
                : phoneRepository.findCurrentByPhone(newValue).map(v -> !v.getUserId().equals(userId)).orElse(false);
        if (occupied) {
            throw new AuthException(field == IdentityField.EMAIL ? "邮箱已被其他用户绑定" : "手机号已被其他用户绑定");
        }

        // 3. 变更类型：首次绑定 BIND；曾被释放过则 REBIND；正常改值 MODIFY
        ChangeType changeType;
        if (oldValue == null) {
            changeType = ChangeType.BIND;
        } else if (isEmail
                ? emailRepository.hasHistory(newValue)
                : phoneRepository.hasHistory(newValue)) {
            changeType = ChangeType.REBIND;
        } else {
            changeType = ChangeType.MODIFY;
        }

        // 4. 时态写入：关闭当前版本 + 插入新版本（同一事务）
        try {
            if (isEmail) {
                emailRepository.closeCurrent(userId, now);
                emailRepository.insertVersion(userId, newValue, changeType, now);
            } else {
                phoneRepository.closeCurrent(userId, now);
                phoneRepository.insertVersion(userId, newValue, changeType, now);
            }
        } catch (DataIntegrityViolationException e) {
            // 并发场景下唯一约束兜底：新值被其他事务抢先绑定
            throw new AuthException("修改失败：" + field.getLabel() + "已被其他用户绑定");
        }

        log.info("用户 {} 修改 {} 成功：{} -> {}（变更类型 {}）",
                userId, field.name(), mask(oldValue), mask(newValue), changeType.name());
    }

    private void requireUser(Long userId) {
        if (!authUserRepository.exists(userId)) {
            throw new AuthException("用户不存在：" + userId);
        }
    }

    private IdentityVersion toVersion(String fieldType, String value, LocalDateTime from,
                                      LocalDateTime to, Boolean isCurrent, String changeType) {
        return IdentityVersion.builder()
                .fieldType(fieldType)
                .value(value)
                .validFrom(from)
                .validTo(to)
                .isCurrent(isCurrent)
                .changeType(changeType)
                .build();
    }

    /// 值掩码：保留前3位与后2位，中间用 *** 代替（日志防泄露）
    private String mask(String value) {
        if (StrUtil.isBlank(value) || value.length() <= 5) {
            return "***";
        }
        return value.substring(0, 3) + "***" + value.substring(value.length() - 2);
    }
}
