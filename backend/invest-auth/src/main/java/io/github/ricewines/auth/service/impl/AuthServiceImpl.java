package io.github.ricewines.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.constant.AuthConstant;
import io.github.ricewines.auth.constant.enums.ChangeType;
import io.github.ricewines.auth.constant.enums.CredentialType;
import io.github.ricewines.auth.constant.enums.TokenType;
import io.github.ricewines.auth.constant.enums.VerifyScene;
import io.github.ricewines.auth.exception.AuthException;
import io.github.ricewines.auth.ldap.LdapAuthenticator;
import io.github.ricewines.auth.ldap.LdapDirectory;
import io.github.ricewines.auth.ldap.LdapUser;
import io.github.ricewines.auth.model.dto.EmailRegisterRequest;
import io.github.ricewines.auth.model.dto.LdapLoginRequest;
import io.github.ricewines.auth.model.dto.LoginRequest;
import io.github.ricewines.auth.model.dto.PasswordLoginRequest;
import io.github.ricewines.auth.model.dto.PasswordRegisterRequest;
import io.github.ricewines.auth.model.dto.SetPasswordRequest;
import io.github.ricewines.auth.model.dto.TokenClaims;
import io.github.ricewines.auth.model.dto.TokenPair;
import io.github.ricewines.auth.model.po.AuthClient;
import io.github.ricewines.auth.model.po.AuthUser;
import io.github.ricewines.auth.model.po.AuthUserCredential;
import io.github.ricewines.auth.model.po.AuthUserEmail;
import io.github.ricewines.auth.model.po.AuthUserPhone;
import io.github.ricewines.auth.repository.AuthClientRepository;
import io.github.ricewines.auth.repository.AuthUserCredentialRepository;
import io.github.ricewines.auth.repository.AuthUserEmailRepository;
import io.github.ricewines.auth.repository.AuthUserPhoneRepository;
import io.github.ricewines.auth.repository.AuthUserRepository;
import io.github.ricewines.auth.service.AuthService;
import io.github.ricewines.auth.service.TokenService;
import io.github.ricewines.auth.service.VerifyCodeService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Pattern;

/// 统一认证服务实现：邮箱验证码、账号密码、LDAP 三种登录方式（池老师出品）
@Slf4j
@Service
@AllArgsConstructor
public class AuthServiceImpl implements AuthService {

    /// 邮箱格式正则
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    /// 手机号格式正则
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^1[3-9]\\d{9}$");
    /// 用户名格式正则：3-32 位字母、数字、下划线、点、短横线
    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("^[A-Za-z0-9_.-]{3,32}$");

    /// 接入应用仓库
    private final AuthClientRepository authClientRepository;
    /// 用户主体仓库
    private final AuthUserRepository authUserRepository;
    /// 邮箱时态表仓库
    private final AuthUserEmailRepository emailRepository;
    /// 手机时态表仓库
    private final AuthUserPhoneRepository phoneRepository;
    /// 用户名 / 密码 / LDAP 凭据仓库
    private final AuthUserCredentialRepository credentialRepository;
    /// 验证码服务
    private final VerifyCodeService verifyCodeService;
    /// 令牌服务
    private final TokenService tokenService;
    /// 认证配置
    private final AuthProperties authProperties;
    /// LDAP 认证器
    private final LdapAuthenticator ldapAuthenticator;
    /// LDAP 目录读写（邮箱、用户名、密码均以 OpenLDAP 为权威存储）
    private final LdapDirectory ldapDirectory;

    @Override
    public void sendCode(String clientId, String scene, String target) {
        // 1. 校验接入系统
        verifyClient(clientId);
        // 2. 解析场景并校验目标格式
        VerifyScene verifyScene = VerifyScene.of(scene);
        validateTarget(verifyScene, target);
        // 3. 发送验证码
        verifyCodeService.sendCode(verifyScene, target);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPair login(LoginRequest request) {
        // 1. 校验接入系统
        verifyClient(request.getClientId());
        // 2. 解析场景并校验目标格式
        VerifyScene scene = VerifyScene.of(request.getScene());
        validateTarget(scene, request.getTarget());
        // 3. 校验验证码
        if (!verifyCodeService.verifyCode(scene, request.getTarget(), request.getCode())) {
            throw new AuthException("验证码错误或已过期");
        }
        // 4. 查找或创建用户（首次登录自动注册）
        Long userId = resolveUser(scene, request.getTarget());
        // 5. 校验账号未被禁用
        ensureUserNormal(userId);
        // 6. 签发令牌对
        return issueTokenPair(userId, request.getClientId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPair registerByPassword(PasswordRegisterRequest request) {
        // 1. 校验接入系统
        verifyClient(request.getClientId());
        // 2. 校验用户名与密码规则
        validateUsername(request.getUsername());
        validatePassword(request.getPassword());
        // 3. 用户名查重（本地映射 + LDAP 目录，占用时立即失败，避免消费验证码）
        if (credentialRepository.findByUsername(request.getUsername()).isPresent()
                || ldapDirectoryEnabled() && ldapDirectory.findByUsername(request.getUsername()).isPresent()) {
            throw new AuthException("用户名已被注册");
        }
        // 4. 判断是否同时设置邮箱
        boolean hasEmail = StrUtil.isNotBlank(request.getEmail());
        if (hasEmail) {
            // 4.1 校验邮箱格式
            validateEmail(request.getEmail());
            // 4.2 设置邮箱必须提供验证码
            if (StrUtil.isBlank(request.getEmailCode())) {
                throw new AuthException("设置邮箱需要提供邮箱验证码");
            }
            // 4.3 邮箱已被占用则提前失败，避免消费验证码
            if (emailRepository.findCurrentByEmail(request.getEmail()).isPresent()
                    || ldapDirectoryEnabled() && ldapDirectory.findByEmail(request.getEmail()).isPresent()) {
                throw new AuthException("邮箱已被其他用户绑定");
            }
            // 4.4 校验邮箱验证码（成功即一次性消费）
            if (!verifyCodeService.verifyCode(VerifyScene.EMAIL, request.getEmail(), request.getEmailCode())) {
                throw new AuthException("邮箱验证码错误或已过期");
            }
        }
        // 5. LDAP 启用时先在目录中创建用户条目（uid + mail + userPassword 均由 OpenLDAP 管理）
        String ldapDn = null;
        if (ldapDirectoryEnabled()) {
            ldapDn = ldapDirectory.createUser(request.getUsername(),
                    hasEmail ? request.getEmail() : null, request.getPassword());
        }
        // 6. 创建用户主体并写入本地映射
        LocalDateTime now = LocalDateTime.now();
        Long userId = authUserRepository.insert(now);
        try {
            // 6.1 写入凭据：LDAP 启用时密码只存目录，本地仅保留用户名与 DN 映射；否则本地 BCrypt 兜底
            if (ldapDirectoryEnabled()) {
                credentialRepository.insert(userId, request.getUsername(), null,
                        CredentialType.LDAP, ldapDn, now);
            } else {
                String passwordHash = BCrypt.hashpw(request.getPassword(), BCrypt.gensalt());
                credentialRepository.insert(userId, request.getUsername(), passwordHash,
                        CredentialType.PASSWORD, null, now);
            }
            // 6.2 如填写邮箱则绑定邮箱版本
            if (hasEmail) {
                ChangeType changeType = emailRepository.hasHistory(request.getEmail())
                        ? ChangeType.REBIND : ChangeType.BIND;
                emailRepository.insertVersion(userId, request.getEmail(), changeType, now);
            }
        } catch (DataIntegrityViolationException e) {
            // 并发场景：唯一约束兜底，补偿删除目录条目后回滚本地事务
            compensateLdapCreate(ldapDn, request.getUsername());
            throw new AuthException("用户名或邮箱已被注册");
        } catch (RuntimeException e) {
            // 其他异常同样回滚目录条目，避免孤儿数据
            compensateLdapCreate(ldapDn, request.getUsername());
            throw e;
        }
        // 7. 记录注册日志（邮箱做脱敏）
        log.info("账号密码注册成功：userId={}, username={}, email={}, ldap={}",
                userId, request.getUsername(), hasEmail ? mask(request.getEmail()) : "未设置", ldapDn != null);
        // 8. 注册即登录，签发令牌对
        return issueTokenPair(userId, request.getClientId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPair registerByEmail(EmailRegisterRequest request) {
        // 1. 校验接入系统
        verifyClient(request.getClientId());
        // 2. 校验邮箱格式
        validateEmail(request.getEmail());
        // 3. 邮箱已注册则提示直接登录（不消费验证码）
        if (emailRepository.findCurrentByEmail(request.getEmail()).isPresent()) {
            throw new AuthException("邮箱已注册，请直接登录");
        }
        // 4. 判断是否同时设置账号密码
        boolean hasPassword = StrUtil.isNotBlank(request.getPassword());
        boolean hasUsername = StrUtil.isNotBlank(request.getUsername());
        if (hasPassword && !hasUsername) {
            throw new AuthException("设置密码时必须提供用户名");
        }
        if (hasUsername) {
            // 4.1 校验用户名与密码规则
            validateUsername(request.getUsername());
            validatePassword(request.getPassword());
            // 4.2 用户名查重（本地映射 + LDAP 目录，占用时立即失败，避免消费验证码）
            if (credentialRepository.findByUsername(request.getUsername()).isPresent()
                    || ldapDirectoryEnabled() && ldapDirectory.findByUsername(request.getUsername()).isPresent()) {
                throw new AuthException("用户名已被注册");
            }
        }
        // 5. 校验邮箱验证码（成功即一次性消费）
        if (!verifyCodeService.verifyCode(VerifyScene.EMAIL, request.getEmail(), request.getCode())) {
            throw new AuthException("验证码错误或已过期");
        }
        // 6. 创建用户主体并绑定邮箱（同一事务）
        LocalDateTime now = LocalDateTime.now();
        Long userId = authUserRepository.insert(now);
        ChangeType changeType = emailRepository.hasHistory(request.getEmail())
                ? ChangeType.REBIND : ChangeType.BIND;
        // 6.1 同时填写用户名与密码时：LDAP 启用则直接写入目录（邮箱、用户名、密码一并落目录）
        String ldapDn = null;
        try {
            emailRepository.insertVersion(userId, request.getEmail(), changeType, now);
            if (hasPassword) {
                if (ldapDirectoryEnabled()) {
                    ldapDn = ldapDirectory.createUser(request.getUsername(), request.getEmail(), request.getPassword());
                    credentialRepository.insert(userId, request.getUsername(), null,
                            CredentialType.LDAP, ldapDn, now);
                } else {
                    String passwordHash = BCrypt.hashpw(request.getPassword(), BCrypt.gensalt());
                    credentialRepository.insert(userId, request.getUsername(), passwordHash,
                            CredentialType.PASSWORD, null, now);
                }
            }
        } catch (DataIntegrityViolationException e) {
            // 唯一约束兜底：补偿删除目录条目并回滚本地事务
            compensateLdapCreate(ldapDn, request.getUsername());
            throw new AuthException("邮箱或用户名已被其他用户绑定");
        } catch (RuntimeException e) {
            // 其他异常同样补偿删除目录条目
            compensateLdapCreate(ldapDn, request.getUsername());
            throw e;
        }
        // 7. 记录注册日志（邮箱做脱敏）
        log.info("邮箱验证码注册成功：userId={}, email={}, changeType={}, withPassword={}, ldap={}",
                userId, mask(request.getEmail()), changeType.name(), hasPassword, ldapDn != null);
        // 8. 注册即登录，签发令牌对（未设置用户名密码时 profileCompleted=false，前端引导完善资料）
        return issueTokenPair(userId, request.getClientId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPair loginByPassword(PasswordLoginRequest request) {
        // 1. 校验接入系统
        verifyClient(request.getClientId());
        // 2. 规整账号入参
        String account = StrUtil.trim(request.getAccount());
        if (StrUtil.isBlank(account)) {
            throw new AuthException("账号不能为空");
        }
        if (StrUtil.isBlank(request.getPassword())) {
            throw new AuthException("密码不能为空");
        }
        // 3. LDAP 启用且目录中存在该账号：OpenLDAP 为权威存储，直接按目录绑定校验密码
        if (ldapDirectoryEnabled() && ldapAuthenticator.isEnabled()) {
            String ldapUsername = null;
            if (EMAIL_PATTERN.matcher(account).matches()) {
                // 邮箱账号：按 mail 反查目录 uid
                ldapUsername = ldapDirectory.findByEmail(account).map(LdapUser::getUsername).orElse(null);
            } else if (USERNAME_PATTERN.matcher(account).matches()) {
                // 用户名账号：按 uid 查目录条目
                ldapUsername = ldapDirectory.findByUsername(account).map(LdapUser::getUsername).orElse(null);
            }
            if (StrUtil.isNotBlank(ldapUsername)) {
                Optional<String> dnOpt = ldapAuthenticator.authenticate(ldapUsername, request.getPassword());
                if (dnOpt.isEmpty()) {
                    // 目录中存在该用户但密码不匹配：权威校验失败直接拒绝
                    throw new AuthException("账号或密码错误");
                }
                Long userId = resolveLdapUser(ldapUsername, dnOpt.get());
                ensureUserNormal(userId);
                return issueTokenPair(userId, request.getClientId());
            }
        }
        // 4. 本地凭据回退（LDAP 未启用 / 历史本地账号）：先按用户名，再按当前邮箱回查
        Optional<AuthUserCredential> credentialOpt = findCredentialByAccount(account);
        // 5. 已设置本地密码：BCrypt 校验
        if (credentialOpt.isPresent() && StrUtil.isNotBlank(credentialOpt.get().getPasswordHash())) {
            AuthUserCredential credential = credentialOpt.get();
            if (!checkPassword(request.getPassword(), credential.getPasswordHash())) {
                throw new AuthException("账号或密码错误");
            }
            // 校验账号状态并签发令牌
            ensureUserNormal(credential.getUserId());
            return issueTokenPair(credential.getUserId(), request.getClientId());
        }
        // 6. 未设置本地密码的 LDAP 目录账号：直接用用户名 + LDAP 密码认证（前端统一走密码登录）
        if (USERNAME_PATTERN.matcher(account).matches() && ldapAuthenticator.isEnabled()) {
            Optional<String> dnOpt = ldapAuthenticator.authenticate(account, request.getPassword());
            if (dnOpt.isPresent()) {
                // 认证成功：复用或建立本地映射用户
                Long userId = resolveLdapUser(account, dnOpt.get());
                ensureUserNormal(userId);
                return issueTokenPair(userId, request.getClientId());
            }
        }
        // 7. 统一失败提示，避免泄露账号是否存在
        throw new AuthException("账号或密码错误");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPair loginByLdap(LdapLoginRequest request) {
        // 1. 校验接入系统
        verifyClient(request.getClientId());
        // 2. 校验 LDAP 开关
        if (!ldapAuthenticator.isEnabled()) {
            throw new AuthException("LDAP 认证未启用");
        }
        // 3. 校验用户名与密码非空
        validateUsername(request.getUsername());
        if (StrUtil.isBlank(request.getPassword())) {
            throw new AuthException("密码不能为空");
        }
        // 4. 向 OpenLDAP 发起绑定认证
        Optional<String> dnOpt = ldapAuthenticator.authenticate(request.getUsername(), request.getPassword());
        if (dnOpt.isEmpty()) {
            throw new AuthException("LDAP 认证失败：用户名或密码错误");
        }
        // 5. 认证成功，定位或创建本地映射用户
        String ldapDn = dnOpt.get();
        Long userId = resolveLdapUser(request.getUsername(), ldapDn);
        // 6. 校验账号状态
        ensureUserNormal(userId);
        // 7. 签发令牌对
        return issueTokenPair(userId, request.getClientId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindEmail(Long userId, String email, String code) {
        // 1. 校验用户ID与邮箱格式
        if (userId == null) {
            throw new AuthException("userId 不能为空");
        }
        validateEmail(email);
        // 2. 校验用户存在
        if (!authUserRepository.exists(userId)) {
            throw new AuthException("用户不存在：" + userId);
        }
        // 3. 判断是否与当前邮箱一致（幂等场景）
        String oldEmail = emailRepository.findCurrentByUserId(userId)
                .map(AuthUserEmail::getEmail).orElse(null);
        if (email.equals(oldEmail)) {
            // 值未变化则无需重复验证码与写版本
            log.info("用户 {} 的邮箱未变化，跳过绑定", userId);
            return;
        }
        // 4. 邮箱被其他用户占用则提前失败，避免消费验证码
        boolean occupied = emailRepository.findCurrentByEmail(email)
                .map(v -> !v.getUserId().equals(userId)).orElse(false);
        if (occupied) {
            throw new AuthException("邮箱已被其他用户绑定");
        }
        // 5. 必须校验邮箱验证码（设置邮箱强制验证）
        if (StrUtil.isBlank(code)
                || !verifyCodeService.verifyCode(VerifyScene.EMAIL, email, code)) {
            throw new AuthException("邮箱验证码错误或已过期");
        }
        // 6. 计算变更类型：首次绑定 BIND，曾被释放 REBIND，其余 MODIFY
        ChangeType changeType;
        if (oldEmail == null) {
            changeType = ChangeType.BIND;
        } else if (emailRepository.hasHistory(email)) {
            changeType = ChangeType.REBIND;
        } else {
            changeType = ChangeType.MODIFY;
        }
        // 7. 时态写入：关闭旧版本 + 插入新版本（同一事务）
        LocalDateTime now = LocalDateTime.now();
        try {
            emailRepository.closeCurrent(userId, now);
            emailRepository.insertVersion(userId, email, changeType, now);
        } catch (DataIntegrityViolationException e) {
            throw new AuthException("绑定失败：邮箱已被其他用户绑定");
        }
        // 8. 同步更新 LDAP 目录条目中的 mail（条目不存在时静默跳过，如尚未完善资料的邮箱用户）
        if (ldapDirectoryEnabled()) {
            credentialRepository.findByUserId(userId)
                    .ifPresent(c -> ldapDirectory.updateEmail(c.getUsername(), email));
        }
        // 9. 记录绑定日志（邮箱脱敏）
        log.info("用户 {} 绑定邮箱成功：{} -> {}（变更类型 {}）",
                userId, mask(oldEmail), mask(email), changeType.name());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setPassword(String authorization, SetPasswordRequest request) {
        // 1. 校验请求参数
        if (request == null) {
            throw new AuthException("请求参数不能为空");
        }
        // 2. 从访问令牌解析用户身份（确保只有已登录用户本人可设置密码）
        String token = extractBearerToken(authorization);
        TokenClaims claims = tokenService.parseAndCheckType(token, TokenType.ACCESS);
        if (verifyCodeService.isBlacklisted(claims.getJti())) {
            throw new AuthException("令牌已失效，请重新登录");
        }
        Long userId = claims.getUserId();
        // 3. 校验用户状态与密码规则
        ensureUserNormal(userId);
        validatePassword(request.getPassword());
        boolean hasUsername = StrUtil.isNotBlank(request.getUsername());
        if (hasUsername) {
            validateUsername(request.getUsername());
        }
        // 4. 查询用户已有凭据与当前邮箱（完善资料时需把邮箱一并同步到目录）
        Optional<AuthUserCredential> existingOpt = credentialRepository.findByUserId(userId);
        String currentEmail = emailRepository.findCurrentByUserId(userId)
                .map(AuthUserEmail::getEmail).orElse(null);
        LocalDateTime now = LocalDateTime.now();
        if (existingOpt.isEmpty()) {
            // 4.1 邮箱验证码注册用户首次设置账号密码（完善资料）：用户名必填
            if (!hasUsername) {
                throw new AuthException("首次设置密码需要提供用户名");
            }
            // 4.2 用户名查重（本地映射 + LDAP 目录，唯一约束兜底并发）
            if (credentialRepository.findByUsername(request.getUsername()).isPresent()
                    || ldapDirectoryEnabled() && ldapDirectory.findByUsername(request.getUsername()).isPresent()) {
                throw new AuthException("用户名已被注册");
            }
            // 4.3 LDAP 启用时先在目录中建档（uid + mail + userPassword）
            String ldapDn = null;
            if (ldapDirectoryEnabled()) {
                ldapDn = ldapDirectory.createUser(request.getUsername(), currentEmail, request.getPassword());
            }
            try {
                if (ldapDirectoryEnabled()) {
                    // 密码由 OpenLDAP 管理，本地仅保留用户名与 DN 映射
                    credentialRepository.insert(userId, request.getUsername(), null,
                            CredentialType.LDAP, ldapDn, now);
                } else {
                    String passwordHash = BCrypt.hashpw(request.getPassword(), BCrypt.gensalt());
                    credentialRepository.insert(userId, request.getUsername(), passwordHash,
                            CredentialType.PASSWORD, null, now);
                }
            } catch (DataIntegrityViolationException e) {
                // 补偿删除目录条目后回滚
                compensateLdapCreate(ldapDn, request.getUsername());
                throw new AuthException("用户名已被注册");
            } catch (RuntimeException e) {
                compensateLdapCreate(ldapDn, request.getUsername());
                throw e;
            }
            // 4.4 记录日志
            log.info("用户 {} 首次设置账号密码成功：username={}, ldap={}", userId, request.getUsername(), ldapDn != null);
            return;
        }
        // 5. 已有凭据（本地密码或 LDAP 用户）：更新密码，保留原认证类型与 LDAP DN
        AuthUserCredential existing = existingOpt.get();
        String username = existing.getUsername();
        if (hasUsername && !username.equals(request.getUsername())) {
            // 5.1 LDAP 以 uid 作为 DN，开启目录后用户名创建即固定，避免目录与本地不一致
            if (ldapDirectoryEnabled()) {
                throw new AuthException("用户名创建后不可修改");
            }
            // 5.2 修改用户名时先查重
            if (credentialRepository.findByUsername(request.getUsername()).isPresent()) {
                throw new AuthException("用户名已被注册");
            }
            username = request.getUsername();
        }
        try {
            if (ldapDirectoryEnabled()) {
                // 5.3 目录管理密码：存在则更新，不存在（历史本地账号）则按当前邮箱补建
                if (!ldapDirectory.updatePassword(existing.getUsername(), request.getPassword())) {
                    ldapDirectory.createUser(existing.getUsername(), currentEmail, request.getPassword());
                }
                credentialRepository.updatePasswordAndUsername(userId, username, null, now);
            } else {
                String passwordHash = BCrypt.hashpw(request.getPassword(), BCrypt.gensalt());
                credentialRepository.updatePasswordAndUsername(userId, username, passwordHash, now);
            }
        } catch (DataIntegrityViolationException e) {
            throw new AuthException("用户名已被注册");
        }
        // 6. 记录日志（不记录密码）
        log.info("用户 {} 更新账号密码成功：username={}, authType={}, ldap={}",
                userId, username, existing.getAuthType(), ldapDirectoryEnabled());
    }

    /// 从 Authorization 头提取 Bearer 令牌
    private String extractBearerToken(String authorization) {
        // 空值校验
        if (StrUtil.isBlank(authorization)) {
            throw new AuthException("缺少 Authorization 请求头");
        }
        // 去掉 Bearer 前缀
        String trimmed = authorization.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return trimmed.substring(7).trim();
        }
        // 兼容裸令牌
        return trimmed;
    }

    @Override
    public TokenPair refresh(String refreshToken) {
        // 1. 解析并校验 refreshToken 类型
        TokenClaims claims = tokenService.parseAndCheckType(refreshToken, TokenType.REFRESH);
        // 2. 黑名单校验
        if (verifyCodeService.isBlacklisted(claims.getJti())) {
            throw new AuthException("令牌已失效，请重新登录");
        }
        // 3. 校验接入系统仍启用
        verifyClient(claims.getClientId());
        // 4. 重新签发令牌对
        return issueTokenPair(claims.getUserId(), claims.getClientId());
    }

    @Override
    public void logout(String accessToken) {
        // 1. 解析令牌
        TokenClaims claims = tokenService.parseAndCheckType(accessToken, TokenType.ACCESS);
        // 2. 计算剩余有效期并加入黑名单
        long ttlMillis = Math.max(0, claims.getExpiresAt() - System.currentTimeMillis());
        verifyCodeService.blacklist(claims.getJti(), ttlMillis);
        // 3. 记录登出日志
        log.info("用户 {} 登出，令牌 {} 已加入黑名单", claims.getUserId(), claims.getJti());
    }

    @Override
    public TokenClaims validateToken(String token, String clientIdOpt) {
        // 1. 解析令牌并校验类型
        TokenClaims claims = tokenService.parseAndCheckType(token, TokenType.ACCESS);
        // 2. 黑名单校验
        if (verifyCodeService.isBlacklisted(claims.getJti())) {
            throw new AuthException("令牌已登出");
        }
        // 3. 多系统隔离：若调用方指定了 clientId，则必须与令牌中的一致
        if (StrUtil.isNotBlank(clientIdOpt) && !clientIdOpt.equals(claims.getClientId())) {
            throw new AuthException("令牌与接入系统不匹配");
        }
        // 4. 返回令牌声明
        return claims;
    }

    /// 校验接入系统是否启用
    private void verifyClient(String clientId) {
        // 非空校验
        if (StrUtil.isBlank(clientId)) {
            throw new AuthException("clientId 不能为空");
        }
        // 查询启用状态的应用
        Optional<AuthClient> client = authClientRepository.findEnabledByClientId(clientId);
        if (client.isEmpty()) {
            throw new AuthException("接入系统未注册或已禁用：" + clientId);
        }
    }

    /// 按账号查找凭据：支持用户名与当前邮箱
    private Optional<AuthUserCredential> findCredentialByAccount(String account) {
        // 1. 优先按用户名匹配
        Optional<AuthUserCredential> byUsername = credentialRepository.findByUsername(account);
        if (byUsername.isPresent() || !EMAIL_PATTERN.matcher(account).matches()) {
            return byUsername;
        }
        // 2. 账号是邮箱时，经邮箱时态表反查用户凭据
        return emailRepository.findCurrentByEmail(account)
                .flatMap(e -> credentialRepository.findByUserId(e.getUserId()));
    }

    /// LDAP 登录成功后映射本地用户：已存在则复用，不存在则建档
    private Long resolveLdapUser(String username, String ldapDn) {
        // 1. 按用户名查询已有凭据
        Optional<AuthUserCredential> existing = credentialRepository.findByUsername(username);
        if (existing.isPresent()) {
            AuthUserCredential credential = existing.get();
            // 1.1 开启目录后目录为权威存储：同一 uid 的本地映射直接复用（注册时两侧同步建档）
            if (StrUtil.isBlank(credential.getLdapDn())) {
                credentialRepository.updateLdapDn(credential.getUserId(), ldapDn, LocalDateTime.now());
            }
            // 1.2 返回已映射用户ID
            return credential.getUserId();
        }
        // 2. 首次 LDAP 登录：创建主体 + LDAP 凭据（本地不存密码）
        LocalDateTime now = LocalDateTime.now();
        Long userId = authUserRepository.insert(now);
        try {
            // 用户名唯一约束兜底并发重复建档
            credentialRepository.insert(userId, username, null, CredentialType.LDAP, ldapDn, now);
        } catch (DataIntegrityViolationException e) {
            // 并发场景下回查已建档用户
            return credentialRepository.findByUsername(username)
                    .map(AuthUserCredential::getUserId)
                    .orElseThrow(() -> new AuthException("LDAP 用户建档失败，请稍后重试"));
        }
        // 3. 记录首次建档日志
        log.info("LDAP 用户首次登录，已建立本地映射：userId={}, username={}, dn={}", userId, username, ldapDn);
        // 4. 返回新用户ID
        return userId;
    }

    /// 查找用户，不存在则按场景自动注册（时态表：查当前版本，首次注册写入 BIND 版本）
    private Long resolveUser(VerifyScene scene, String target) {
        // 1. 按时态表当前版本查找身份
        Optional<Long> existing = scene == VerifyScene.EMAIL
                ? emailRepository.findCurrentByEmail(target).map(AuthUserEmail::getUserId)
                : phoneRepository.findCurrentByPhone(target).map(AuthUserPhone::getUserId);
        if (existing.isPresent()) {
            return existing.get();
        }

        // 2. 首次登录：创建主体 + 写入该身份版本（同一事务）
        //    该值若曾被他人释放过，标记为 REBIND，否则 BIND
        LocalDateTime now = LocalDateTime.now();
        Long userId = authUserRepository.insert(now);
        ChangeType changeType;
        if (scene == VerifyScene.EMAIL) {
            changeType = emailRepository.hasHistory(target) ? ChangeType.REBIND : ChangeType.BIND;
            emailRepository.insertVersion(userId, target, changeType, now);
        } else {
            changeType = phoneRepository.hasHistory(target) ? ChangeType.REBIND : ChangeType.BIND;
            phoneRepository.insertVersion(userId, target, changeType, now);
        }
        // 3. 记录自动注册日志
        log.info("新用户自动注册成功：userId={}, scene={}, target={}, changeType={}",
                userId, scene.getLabel(), target, changeType.name());
        // 4. 返回用户ID
        return userId;
    }

    /// 签发令牌对
    private TokenPair issueTokenPair(Long userId, String clientId) {
        // 签发访问令牌与刷新令牌
        String accessToken = tokenService.issue(userId, clientId, TokenType.ACCESS);
        String refreshToken = tokenService.issue(userId, clientId, TokenType.REFRESH);
        // 判断资料是否已完善（存在凭据且用户名非空）：false 时前端引导进入完善资料页
        boolean profileCompleted = credentialRepository.findByUserId(userId)
                .map(c -> StrUtil.isNotBlank(c.getUsername()))
                .orElse(false);
        // 组装令牌对响应
        return TokenPair.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(authProperties.getJwt().getAccessTtl().getSeconds())
                .userId(userId)
                .clientId(clientId)
                .profileCompleted(profileCompleted)
                .build();
    }

    /// LDAP 目录存储是否启用
    private boolean ldapDirectoryEnabled() {
        // 目录实现为空或未启用均视为关闭
        return ldapDirectory != null && ldapDirectory.isEnabled();
    }

    /// 补偿回滚：本地事务失败时删除刚创建的 LDAP 条目
    private void compensateLdapCreate(String ldapDn, String username) {
        // 未在目录建档则无需补偿
        if (StrUtil.isBlank(ldapDn) || !ldapDirectoryEnabled()) {
            return;
        }
        try {
            // 删除刚创建的目录条目，避免孤儿数据
            ldapDirectory.deleteUser(username);
        } catch (Exception e) {
            // 补偿失败仅记录日志，不掩盖原始异常
            log.error("补偿删除 LDAP 用户条目失败：username={}, message={}", username, e.getMessage());
        }
    }

    /// 校验目标格式
    private void validateTarget(VerifyScene scene, String target) {
        // 按场景选择正则
        boolean valid = switch (scene) {
            case EMAIL -> EMAIL_PATTERN.matcher(target).matches();
            case PHONE -> PHONE_PATTERN.matcher(target).matches();
        };
        // 格式不合法则抛出业务异常
        if (!valid) {
            throw new AuthException(scene.getLabel() + "格式不正确：" + target);
        }
    }

    /// 校验邮箱格式
    private void validateEmail(String email) {
        // 空值或不符合邮箱正则均拒绝
        if (StrUtil.isBlank(email) || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new AuthException("邮箱格式不正确：" + email);
        }
    }

    /// 校验用户名格式
    private void validateUsername(String username) {
        // 空值或不符合用户名正则均拒绝（同时防御 LDAP DN 注入与超长输入）
        if (StrUtil.isBlank(username) || !USERNAME_PATTERN.matcher(username).matches()) {
            throw new AuthException("用户名格式不正确：需为 3-32 位字母、数字、下划线、点或短横线");
        }
    }

    /// 校验密码复杂度
    private void validatePassword(String password) {
        // 长度范围校验
        int len = password == null ? 0 : password.length();
        if (len < AuthConstant.PASSWORD_MIN_LENGTH || len > AuthConstant.PASSWORD_MAX_LENGTH) {
            throw new AuthException("密码长度需为 " + AuthConstant.PASSWORD_MIN_LENGTH
                    + "-" + AuthConstant.PASSWORD_MAX_LENGTH + " 位");
        }
    }

    /// BCrypt 校验密码，异常统一视为失败
    private boolean checkPassword(String rawPassword, String passwordHash) {
        // 参数为空直接失败
        if (StrUtil.isBlank(rawPassword) || StrUtil.isBlank(passwordHash)) {
            return false;
        }
        try {
            // 比对明文与哈希
            return BCrypt.checkpw(rawPassword, passwordHash);
        } catch (Exception e) {
            // 哈希格式非法等异常统一视为校验失败
            log.warn("密码哈希校验异常：{}", e.getMessage());
            return false;
        }
    }

    /// 校验账号未被禁用
    private void ensureUserNormal(Long userId) {
        // 查询用户主体
        AuthUser user = authUserRepository.findByUserId(userId)
                .orElseThrow(() -> new AuthException("用户不存在：" + userId));
        // 状态非正常则拒绝登录
        if (user.getStatus() == null || user.getStatus() != AuthUser.STATUS_NORMAL) {
            throw new AuthException("账号已被禁用");
        }
    }

    /// 值掩码：保留前3位与后2位，中间用 *** 代替（日志防泄露）
    private String mask(String value) {
        // 空值或过短直接返回掩码
        if (StrUtil.isBlank(value) || value.length() <= 5) {
            return "***";
        }
        // 保留前3位与后2位
        return value.substring(0, 3) + "***" + value.substring(value.length() - 2);
    }
}
