package io.github.ricewines.auth;

import cn.hutool.crypto.digest.BCrypt;
import io.github.ricewines.auth.config.AuthProperties;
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
import io.github.ricewines.auth.repository.AuthClientRepository;
import io.github.ricewines.auth.repository.AuthUserCredentialRepository;
import io.github.ricewines.auth.repository.AuthUserEmailRepository;
import io.github.ricewines.auth.repository.AuthUserPhoneRepository;
import io.github.ricewines.auth.repository.AuthUserRepository;
import io.github.ricewines.auth.service.TokenService;
import io.github.ricewines.auth.service.VerifyCodeService;
import io.github.ricewines.auth.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/// 认证服务单元测试：覆盖邮箱验证码 / 账号密码 / LDAP 注册登录与绑定邮箱（池老师出品）
class AuthServiceImplTest {

    /// 测试用接入系统标识
    private static final String CLIENT_ID = "invest-page";
    /// 测试用用户ID
    private static final Long USER_ID = 100L;
    /// 测试用明文密码（满足 8 位长度要求）
    private static final String RAW_PASSWORD = "Passw0rd!2026";
    /// 测试用邮箱
    private static final String EMAIL = "tester@example.com";

    private AuthClientRepository clientRepository;
    private AuthUserRepository userRepository;
    private AuthUserEmailRepository emailRepository;
    private AuthUserPhoneRepository phoneRepository;
    private AuthUserCredentialRepository credentialRepository;
    private VerifyCodeService verifyCodeService;
    private TokenService tokenService;
    private LdapAuthenticator ldapAuthenticator;
    private LdapDirectory ldapDirectory;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        // 创建各依赖 Mock
        clientRepository = mock(AuthClientRepository.class);
        userRepository = mock(AuthUserRepository.class);
        emailRepository = mock(AuthUserEmailRepository.class);
        phoneRepository = mock(AuthUserPhoneRepository.class);
        credentialRepository = mock(AuthUserCredentialRepository.class);
        verifyCodeService = mock(VerifyCodeService.class);
        tokenService = mock(TokenService.class);
        ldapAuthenticator = mock(LdapAuthenticator.class);
        ldapDirectory = mock(LdapDirectory.class);
        // 组装被测服务
        authService = new AuthServiceImpl(clientRepository, userRepository, emailRepository,
                phoneRepository, credentialRepository, verifyCodeService, tokenService,
                new AuthProperties(), ldapAuthenticator, ldapDirectory);
        // 通用桩：接入系统启用
        AuthClient client = new AuthClient();
        client.setClientId(CLIENT_ID);
        client.setStatus(AuthClient.STATUS_ENABLED);
        lenient().when(clientRepository.findEnabledByClientId(CLIENT_ID)).thenReturn(Optional.of(client));
        // 通用桩：令牌签发
        lenient().when(tokenService.issue(anyLong(), eq(CLIENT_ID), any(TokenType.class)))
                .thenAnswer(inv -> "token-" + inv.getArgument(2));
        // 通用桩：创建用户返回固定ID
        lenient().when(userRepository.insert(any(LocalDateTime.class))).thenReturn(USER_ID);
        // 通用桩：用户存在且状态正常
        AuthUser normalUser = new AuthUser();
        normalUser.setUserId(USER_ID);
        normalUser.setStatus(AuthUser.STATUS_NORMAL);
        lenient().when(userRepository.findByUserId(USER_ID)).thenReturn(Optional.of(normalUser));
        lenient().when(userRepository.exists(USER_ID)).thenReturn(true);
    }

    /// 构造正常用户主体
    private AuthUser normalUser() {
        AuthUser user = new AuthUser();
        user.setUserId(USER_ID);
        user.setStatus(AuthUser.STATUS_NORMAL);
        return user;
    }

    @Test
    void testRegisterByEmailSuccess() {
        // 邮箱未注册、验证码正确
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("123456");
        // 执行注册
        TokenPair pair = authService.registerByEmail(request);
        // 断言：签发令牌并写入 BIND 邮箱版本
        assertEquals(USER_ID, pair.getUserId());
        verify(userRepository).insert(any(LocalDateTime.class));
        verify(emailRepository).insertVersion(eq(USER_ID), eq(EMAIL), eq(ChangeType.BIND), any(LocalDateTime.class));
    }

    @Test
    void testRegisterByEmailDuplicateRejected() {
        // 邮箱已被现有用户占用
        AuthUserEmail existing = new AuthUserEmail();
        existing.setUserId(200L);
        existing.setEmail(EMAIL);
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.of(existing));
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("123456");
        // 期望报错且不消费验证码
        AuthException ex = assertThrows(AuthException.class, () -> authService.registerByEmail(request));
        assertTrue(ex.getMessage().contains("已注册"));
        verify(verifyCodeService, never()).verifyCode(any(), anyString(), anyString());
    }

    @Test
    void testRegisterByEmailWrongCodeRejected() {
        // 验证码校验失败
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "000000")).thenReturn(false);
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("000000");
        // 期望报错且不创建用户
        assertThrows(AuthException.class, () -> authService.registerByEmail(request));
        verify(userRepository, never()).insert(any(LocalDateTime.class));
    }

    @Test
    void testRegisterByPasswordWithoutEmail() {
        // 用户名未被占用
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.empty());
        PasswordRegisterRequest request = new PasswordRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("chixu");
        request.setPassword(RAW_PASSWORD);
        // 执行注册
        TokenPair pair = authService.registerByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
        // 捕获凭据写入参数并验证密码已 BCrypt 加密
        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(credentialRepository).insert(eq(USER_ID), eq("chixu"), hashCaptor.capture(),
                eq(CredentialType.PASSWORD), eq(null), any(LocalDateTime.class));
        String hash = hashCaptor.getValue();
        assertNotNull(hash);
        assertFalse(RAW_PASSWORD.equals(hash));
        assertTrue(BCrypt.checkpw(RAW_PASSWORD, hash));
        // 未设置邮箱不写邮箱版本
        verify(emailRepository, never()).insertVersion(anyLong(), anyString(), any(), any());
    }

    @Test
    void testRegisterByPasswordWithVerifiedEmail() {
        // 用户名未占用、邮箱未占用、验证码正确
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.empty());
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        PasswordRegisterRequest request = new PasswordRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("chixu");
        request.setPassword(RAW_PASSWORD);
        request.setEmail(EMAIL);
        request.setEmailCode("123456");
        // 执行注册
        TokenPair pair = authService.registerByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：先校验验证码，再写入凭据与邮箱版本
        verify(verifyCodeService).verifyCode(VerifyScene.EMAIL, EMAIL, "123456");
        verify(emailRepository).insertVersion(eq(USER_ID), eq(EMAIL), eq(ChangeType.BIND), any(LocalDateTime.class));
    }

    @Test
    void testRegisterByPasswordWithEmailMissingCodeRejected() {
        // 用户名未占用，但填了邮箱没填验证码
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.empty());
        PasswordRegisterRequest request = new PasswordRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("chixu");
        request.setPassword(RAW_PASSWORD);
        request.setEmail(EMAIL);
        // 期望报错
        AuthException ex = assertThrows(AuthException.class, () -> authService.registerByPassword(request));
        assertTrue(ex.getMessage().contains("验证码"));
        verify(userRepository, never()).insert(any(LocalDateTime.class));
    }

    @Test
    void testRegisterByPasswordDuplicateUsernameRejected() {
        // 用户名已存在
        AuthUserCredential existing = new AuthUserCredential();
        existing.setUserId(200L);
        existing.setUsername("chixu");
        existing.setAuthType(CredentialType.PASSWORD.getCode());
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.of(existing));
        PasswordRegisterRequest request = new PasswordRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("chixu");
        request.setPassword(RAW_PASSWORD);
        // 期望报错
        AuthException ex = assertThrows(AuthException.class, () -> authService.registerByPassword(request));
        assertTrue(ex.getMessage().contains("用户名"));
    }

    @Test
    void testRegisterByPasswordTooShortRejected() {
        // 密码不足 8 位
        PasswordRegisterRequest request = new PasswordRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("chixu");
        request.setPassword("short");
        // 期望报错
        AuthException ex = assertThrows(AuthException.class, () -> authService.registerByPassword(request));
        assertTrue(ex.getMessage().contains("密码长度"));
    }

    @Test
    void testLoginByPasswordWithUsernameSuccess() {
        // 准备已注册的密码账号
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("chixu");
        credential.setAuthType(CredentialType.PASSWORD.getCode());
        credential.setPasswordHash(BCrypt.hashpw(RAW_PASSWORD, BCrypt.gensalt()));
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("chixu");
        request.setPassword(RAW_PASSWORD);
        // 执行登录
        TokenPair pair = authService.loginByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言签发了访问与刷新令牌
        verify(tokenService).issue(USER_ID, CLIENT_ID, TokenType.ACCESS);
        verify(tokenService).issue(USER_ID, CLIENT_ID, TokenType.REFRESH);
    }

    @Test
    void testLoginByPasswordWrongPasswordRejected() {
        // 准备已注册的密码账号
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("chixu");
        credential.setAuthType(CredentialType.PASSWORD.getCode());
        credential.setPasswordHash(BCrypt.hashpw(RAW_PASSWORD, BCrypt.gensalt()));
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("chixu");
        request.setPassword("WrongPassword!");
        // 期望报错
        AuthException ex = assertThrows(AuthException.class, () -> authService.loginByPassword(request));
        assertEquals("账号或密码错误", ex.getMessage());
    }

    @Test
    void testLoginByPasswordWithEmailAccountSuccess() {
        // 邮箱反查用户与凭据
        AuthUserEmail email = new AuthUserEmail();
        email.setUserId(USER_ID);
        email.setEmail(EMAIL);
        withinEmailLookup(email);
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("chixu");
        credential.setAuthType(CredentialType.PASSWORD.getCode());
        credential.setPasswordHash(BCrypt.hashpw(RAW_PASSWORD, BCrypt.gensalt()));
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.of(email));
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount(EMAIL);
        request.setPassword(RAW_PASSWORD);
        // 执行登录
        TokenPair pair = authService.loginByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
    }

    /// 辅助：邮箱登录场景下用户名查询为空
    private void withinEmailLookup(AuthUserEmail email) {
        when(credentialRepository.findByUsername(email.getEmail())).thenReturn(Optional.empty());
    }

    @Test
    void testLoginByPasswordForLdapAccountWithoutLdapFallbackRejected() {
        // LDAP 账号无本地密码，且 LDAP 认证关闭时统一拒绝（不泄露账号是否存在）
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("onkel");
        credential.setAuthType(CredentialType.LDAP.getCode());
        when(credentialRepository.findByUsername("onkel")).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("onkel");
        request.setPassword(RAW_PASSWORD);
        // 期望统一账号或密码错误
        AuthException ex = assertThrows(AuthException.class, () -> authService.loginByPassword(request));
        assertTrue(ex.getMessage().contains("账号或密码错误"));
    }

    @Test
    void testLoginByLdapProvisionNewUser() {
        // LDAP 启用且绑定成功
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.authenticate("onkel", "poolpool"))
                .thenReturn(Optional.of("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io"));
        when(credentialRepository.findByUsername("onkel")).thenReturn(Optional.empty());
        LdapLoginRequest request = new LdapLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("onkel");
        request.setPassword("poolpool");
        // 执行首次 LDAP 登录
        TokenPair pair = authService.loginByLdap(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：建立了 LDAP 类型的本地映射
        verify(credentialRepository).insert(eq(USER_ID), eq("onkel"), eq(null),
                eq(CredentialType.LDAP), eq("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io"),
                any(LocalDateTime.class));
    }

    @Test
    void testLoginByLdapExistingUserReused() {
        // LDAP 认证成功且已有映射
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.authenticate("onkel", "poolpool")).thenReturn(Optional.of("uid=onkel,dn"));
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("onkel");
        credential.setAuthType(CredentialType.LDAP.getCode());
        credential.setLdapDn("uid=onkel,dn");
        when(credentialRepository.findByUsername("onkel")).thenReturn(Optional.of(credential));
        LdapLoginRequest request = new LdapLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("onkel");
        request.setPassword("poolpool");
        // 执行登录
        TokenPair pair = authService.loginByLdap(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：不重复创建用户
        verify(userRepository, never()).insert(any(LocalDateTime.class));
    }

    @Test
    void testLoginByLdapExistingLocalMappingReused() {
        // 目录为权威存储：同名本地映射（注册时同步建档）直接复用，不重复建用户
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.authenticate("chixu", "poolpool")).thenReturn(Optional.of("uid=chixu,dn"));
        AuthUserCredential local = new AuthUserCredential();
        local.setUserId(USER_ID);
        local.setUsername("chixu");
        local.setAuthType(CredentialType.PASSWORD.getCode());
        when(credentialRepository.findByUsername("chixu")).thenReturn(Optional.of(local));
        LdapLoginRequest request = new LdapLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("chixu");
        request.setPassword("poolpool");
        // 执行登录：复用已有映射并回填 LDAP DN
        TokenPair pair = authService.loginByLdap(request);
        assertEquals(USER_ID, pair.getUserId());
        verify(credentialRepository).updateLdapDn(eq(USER_ID), eq("uid=chixu,dn"), any(LocalDateTime.class));
        verify(userRepository, never()).insert(any(LocalDateTime.class));
    }

    @Test
    void testLoginByLdapWrongCredentialsRejected() {
        // 绑定失败返回空
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.authenticate("onkel", "bad")).thenReturn(Optional.empty());
        LdapLoginRequest request = new LdapLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("onkel");
        request.setPassword("bad");
        // 期望报错
        AuthException ex = assertThrows(AuthException.class, () -> authService.loginByLdap(request));
        assertTrue(ex.getMessage().contains("LDAP 认证失败"));
    }

    @Test
    void testLoginByLdapDisabledRejected() {
        // LDAP 未启用
        when(ldapAuthenticator.isEnabled()).thenReturn(false);
        LdapLoginRequest request = new LdapLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setUsername("onkel");
        request.setPassword("poolpool");
        // 期望报错
        AuthException ex = assertThrows(AuthException.class, () -> authService.loginByLdap(request));
        assertTrue(ex.getMessage().contains("未启用"));
    }

    @Test
    void testBindEmailSuccess() {
        // 用户尚无邮箱、验证码正确
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.empty());
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        // 执行绑定邮箱
        authService.bindEmail(USER_ID, EMAIL, "123456");
        // 断言：时态表关闭旧版本并写入 BIND 新版本
        verify(emailRepository).closeCurrent(eq(USER_ID), any(LocalDateTime.class));
        verify(emailRepository).insertVersion(eq(USER_ID), eq(EMAIL), eq(ChangeType.BIND), any(LocalDateTime.class));
    }

    @Test
    void testBindEmailWrongCodeRejected() {
        // 用户尚无邮箱、验证码错误
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.empty());
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "000000")).thenReturn(false);
        // 期望报错且不写版本
        assertThrows(AuthException.class, () -> authService.bindEmail(USER_ID, EMAIL, "000000"));
        verify(emailRepository, never()).closeCurrent(anyLong(), any(LocalDateTime.class));
    }

    @Test
    void testBindEmailOccupiedByOtherRejected() {
        // 邮箱已被其他用户占用
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.empty());
        AuthUserEmail occupied = new AuthUserEmail();
        occupied.setUserId(200L);
        occupied.setEmail(EMAIL);
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.of(occupied));
        // 期望报错且不消费验证码
        AuthException ex = assertThrows(AuthException.class, () -> authService.bindEmail(USER_ID, EMAIL, "123456"));
        assertTrue(ex.getMessage().contains("其他用户"));
        verify(verifyCodeService, never()).verifyCode(any(), anyString(), anyString());
    }

    @Test
    void testBindEmailSameValueIdempotent() {
        // 当前邮箱与目标一致
        AuthUserEmail current = new AuthUserEmail();
        current.setUserId(USER_ID);
        current.setEmail(EMAIL);
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.of(current));
        // 执行绑定：直接返回，无需验证码与写入
        authService.bindEmail(USER_ID, EMAIL, null);
        verify(verifyCodeService, never()).verifyCode(any(), anyString(), anyString());
        verify(emailRepository, never()).insertVersion(anyLong(), anyString(), any(), any());
    }

    @Test
    void testLegacyEmailCodeLoginAutoRegister() {
        // 旧版邮箱验证码登录：邮箱不存在则自动注册
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        LoginRequest request = new LoginRequest();
        request.setClientId(CLIENT_ID);
        request.setScene("EMAIL");
        request.setTarget(EMAIL);
        request.setCode("123456");
        // 执行登录
        TokenPair pair = authService.login(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：自动创建用户并绑定邮箱
        verify(emailRepository).insertVersion(eq(USER_ID), eq(EMAIL), eq(ChangeType.BIND), any(LocalDateTime.class));
    }

    /// 构造已登录访问令牌声明
    private void stubAccessToken() {
        TokenClaims claims = TokenClaims.builder()
                .userId(USER_ID)
                .clientId(CLIENT_ID)
                .tokenType(TokenType.ACCESS)
                .jti("jti-test-1")
                .expiresAt(System.currentTimeMillis() + 3600_000L)
                .build();
        when(tokenService.parseAndCheckType("access-token", TokenType.ACCESS)).thenReturn(claims);
        when(verifyCodeService.isBlacklisted("jti-test-1")).thenReturn(false);
    }

    @Test
    void testRegisterByEmailWithUsernameAndPassword() {
        // 邮箱验证码注册同时设置账号密码
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(credentialRepository.findByUsername("chixu_new")).thenReturn(Optional.empty());
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("123456");
        request.setUsername("chixu_new");
        request.setPassword(RAW_PASSWORD);
        // 执行注册
        TokenPair pair = authService.registerByEmail(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：邮箱与密码凭据同时写入
        verify(emailRepository).insertVersion(eq(USER_ID), eq(EMAIL), eq(ChangeType.BIND), any(LocalDateTime.class));
        verify(credentialRepository).insert(eq(USER_ID), eq("chixu_new"), anyString(),
                eq(CredentialType.PASSWORD), eq(null), any(LocalDateTime.class));
    }

    @Test
    void testRegisterByEmailWithPasswordButNoUsernameRejected() {
        // 设置密码但未提供用户名
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("123456");
        request.setPassword(RAW_PASSWORD);
        // 期望报错且不消费验证码
        AuthException ex = assertThrows(AuthException.class, () -> authService.registerByEmail(request));
        assertTrue(ex.getMessage().contains("用户名"));
        verify(verifyCodeService, never()).verifyCode(any(), anyString(), anyString());
    }

    @Test
    void testSetPasswordForEmailOnlyUser() {
        // 邮箱验证码注册的用户尚无凭据，凭令牌首次设置账号密码
        stubAccessToken();
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        when(credentialRepository.findByUsername("chixu_email")).thenReturn(Optional.empty());
        SetPasswordRequest request = new SetPasswordRequest();
        request.setUsername("chixu_email");
        request.setPassword(RAW_PASSWORD);
        // 执行设置
        authService.setPassword("Bearer access-token", request);
        // 断言：写入 PASSWORD 凭据
        verify(credentialRepository).insert(eq(USER_ID), eq("chixu_email"), anyString(),
                eq(CredentialType.PASSWORD), eq(null), any(LocalDateTime.class));
    }

    @Test
    void testSetPasswordForEmailOnlyUserWithoutUsernameRejected() {
        // 首次设置密码不提供用户名应拒绝
        stubAccessToken();
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        SetPasswordRequest request = new SetPasswordRequest();
        request.setPassword(RAW_PASSWORD);
        AuthException ex = assertThrows(AuthException.class, () -> authService.setPassword("Bearer access-token", request));
        assertTrue(ex.getMessage().contains("用户名"));
    }

    @Test
    void testSetPasswordForLdapUserKeepsLdapDn() {
        // LDAP 用户追加本地密码：保留 LDAP 认证类型与 DN
        stubAccessToken();
        AuthUserCredential ldapCredential = new AuthUserCredential();
        ldapCredential.setUserId(USER_ID);
        ldapCredential.setUsername("onkel");
        ldapCredential.setAuthType(CredentialType.LDAP.getCode());
        ldapCredential.setLdapDn("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(ldapCredential));
        SetPasswordRequest request = new SetPasswordRequest();
        request.setPassword(RAW_PASSWORD);
        // 执行设置
        authService.setPassword("Bearer access-token", request);
        // 断言：仅更新密码与用户名，不覆盖 LDAP DN
        verify(credentialRepository).updatePasswordAndUsername(eq(USER_ID), eq("onkel"), anyString(), any(LocalDateTime.class));
        verify(credentialRepository, never()).insert(anyLong(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void testPasswordLoginFallbackToLdapDirectory() {
        // 纯 LDAP 用户（未设本地密码）：密码登录自动回退 OpenLDAP 绑定认证
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.authenticate("onkel", "ldappass"))
                .thenReturn(Optional.of("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io"));
        when(credentialRepository.findByUsername("onkel")).thenReturn(Optional.empty());
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("onkel");
        request.setPassword("ldappass");
        // 执行登录
        TokenPair pair = authService.loginByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：建立 LDAP 本地映射，本地不存密码
        verify(credentialRepository).insert(eq(USER_ID), eq("onkel"), eq(null),
                eq(CredentialType.LDAP), eq("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io"), any(LocalDateTime.class));
    }

    @Test
    void testPasswordLoginLdapFailedRejected() {
        // LDAP 用户名但密码错误：拒绝登录
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.authenticate("onkel", "wrongpass")).thenReturn(Optional.empty());
        when(credentialRepository.findByUsername("onkel")).thenReturn(Optional.empty());
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("onkel");
        request.setPassword("wrongpass");
        AuthException ex = assertThrows(AuthException.class, () -> authService.loginByPassword(request));
        assertTrue(ex.getMessage().contains("账号或密码错误"));
        verify(credentialRepository, never()).insert(anyLong(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void testPasswordLoginWithLdapHybridCredential() {
        // LDAP 用户设置了本地密码后，可以通过密码登录（用户名或邮箱）
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("onkel");
        credential.setAuthType(CredentialType.LDAP.getCode());
        credential.setLdapDn("uid=onkel,ou=user,dc=ricewines,dc=github,dc=io");
        credential.setPasswordHash(BCrypt.hashpw(RAW_PASSWORD, BCrypt.gensalt()));
        when(credentialRepository.findByUsername("onkel")).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("onkel");
        request.setPassword(RAW_PASSWORD);
        // 执行登录
        TokenPair pair = authService.loginByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
    }

    @Test
    void testRegisterByEmailOnlyWhenLdapEnabledNeedsProfile() {
        // 邮箱验证码注册（不填用户名密码）：只建邮箱用户，返回 profileCompleted=false，不写目录
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("123456");
        // 执行注册
        TokenPair pair = authService.registerByEmail(request);
        assertEquals(USER_ID, pair.getUserId());
        assertEquals(Boolean.FALSE, pair.getProfileCompleted());
        verify(ldapDirectory, never()).createUser(anyString(), any(), anyString());
        verify(credentialRepository, never()).insert(anyLong(), anyString(), any(), any(), any(), any());
    }

    @Test
    void testRegisterByEmailWithPasswordWritesLdapDirectory() {
        // LDAP 启用：邮箱验证码注册同时带用户名密码，一步写入 OpenLDAP 目录
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(ldapDirectory.findByUsername("chixu_ldap")).thenReturn(Optional.empty());
        when(ldapDirectory.createUser("chixu_ldap", EMAIL, RAW_PASSWORD))
                .thenReturn("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io");
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(credentialRepository.findByUsername("chixu_ldap")).thenReturn(Optional.empty());
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        EmailRegisterRequest request = new EmailRegisterRequest();
        request.setClientId(CLIENT_ID);
        request.setEmail(EMAIL);
        request.setCode("123456");
        request.setUsername("chixu_ldap");
        request.setPassword(RAW_PASSWORD);
        // 执行注册
        TokenPair pair = authService.registerByEmail(request);
        assertEquals(USER_ID, pair.getUserId());
        // 断言：目录建档成功，本地仅保存用户名与 DN 映射（不落密码哈希）
        verify(ldapDirectory).createUser("chixu_ldap", EMAIL, RAW_PASSWORD);
        verify(credentialRepository).insert(eq(USER_ID), eq("chixu_ldap"), eq(null),
                eq(CredentialType.LDAP), eq("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io"),
                any(LocalDateTime.class));
        verify(verifyCodeService).verifyCode(VerifyScene.EMAIL, EMAIL, "123456");
    }

    @Test
    void testSetPasswordCompletesProfileInLdap() {
        // 邮箱注册用户凭令牌完善用户名与密码：目录创建 uid + mail + userPassword
        stubAccessToken();
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(ldapDirectory.findByUsername("chixu_full")).thenReturn(Optional.empty());
        when(ldapDirectory.createUser("chixu_full", EMAIL, RAW_PASSWORD))
                .thenReturn("uid=chixu_full,ou=user,dc=ricewines,dc=github,dc=io");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        when(credentialRepository.findByUsername("chixu_full")).thenReturn(Optional.empty());
        AuthUserEmail email = new AuthUserEmail();
        email.setUserId(USER_ID);
        email.setEmail(EMAIL);
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.of(email));
        SetPasswordRequest request = new SetPasswordRequest();
        request.setUsername("chixu_full");
        request.setPassword(RAW_PASSWORD);
        // 执行完善资料
        authService.setPassword("Bearer access-token", request);
        // 断言：目录写入邮箱与密码，本地写入 LDAP 类型映射
        verify(ldapDirectory).createUser("chixu_full", EMAIL, RAW_PASSWORD);
        verify(credentialRepository).insert(eq(USER_ID), eq("chixu_full"), eq(null),
                eq(CredentialType.LDAP), eq("uid=chixu_full,ou=user,dc=ricewines,dc=github,dc=io"),
                any(LocalDateTime.class));
    }

    @Test
    void testSetPasswordCompensatesLdapWhenLocalInsertFails() {
        // 本地唯一约束失败时补偿删除刚创建的目录条目
        stubAccessToken();
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(ldapDirectory.findByUsername("chixu_full")).thenReturn(Optional.empty());
        when(ldapDirectory.createUser("chixu_full", EMAIL, RAW_PASSWORD))
                .thenReturn("uid=chixu_full,ou=user,dc=ricewines,dc=github,dc=io");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        when(credentialRepository.findByUsername("chixu_full")).thenReturn(Optional.empty());
        AuthUserEmail email = new AuthUserEmail();
        email.setUserId(USER_ID);
        email.setEmail(EMAIL);
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.of(email));
        when(credentialRepository.insert(anyLong(), anyString(), any(), any(), any(), any(LocalDateTime.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("dup"));
        SetPasswordRequest request = new SetPasswordRequest();
        request.setUsername("chixu_full");
        request.setPassword(RAW_PASSWORD);
        // 期望抛出业务异常并回滚目录条目
        assertThrows(AuthException.class, () -> authService.setPassword("Bearer access-token", request));
        verify(ldapDirectory).deleteUser("chixu_full");
    }

    @Test
    void testLoginByPasswordViaLdapDirectoryByUsername() {
        // LDAP 启用：账号密码登录直接走 OpenLDAP 权威校验
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapDirectory.findByUsername("chixu_ldap"))
                .thenReturn(Optional.of(new LdapUser("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io", "chixu_ldap", EMAIL)));
        when(ldapAuthenticator.authenticate("chixu_ldap", RAW_PASSWORD))
                .thenReturn(Optional.of("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io"));
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("chixu_ldap");
        credential.setAuthType(CredentialType.LDAP.getCode());
        credential.setLdapDn("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io");
        when(credentialRepository.findByUsername("chixu_ldap")).thenReturn(Optional.of(credential));
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("chixu_ldap");
        request.setPassword(RAW_PASSWORD);
        TokenPair pair = authService.loginByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
        assertEquals(Boolean.TRUE, pair.getProfileCompleted());
    }

    @Test
    void testLoginByPasswordViaLdapDirectoryByEmail() {
        // LDAP 启用：邮箱作为账号时先按 mail 反查 uid，再走目录绑定校验
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapDirectory.findByEmail(EMAIL))
                .thenReturn(Optional.of(new LdapUser("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io", "chixu_ldap", EMAIL)));
        when(ldapAuthenticator.authenticate("chixu_ldap", RAW_PASSWORD))
                .thenReturn(Optional.of("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io"));
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("chixu_ldap");
        credential.setAuthType(CredentialType.LDAP.getCode());
        credential.setLdapDn("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io");
        when(credentialRepository.findByUsername("chixu_ldap")).thenReturn(Optional.of(credential));
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount(EMAIL);
        request.setPassword(RAW_PASSWORD);
        TokenPair pair = authService.loginByPassword(request);
        assertEquals(USER_ID, pair.getUserId());
        verify(ldapDirectory).findByEmail(EMAIL);
    }

    @Test
    void testLoginByPasswordLdapRejectsWrongPasswordEvenIfLocalHashMatches() {
        // LDAP 启用且目录存在该账号：密码以目录为准，绑定失败直接拒绝
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(ldapAuthenticator.isEnabled()).thenReturn(true);
        when(ldapDirectory.findByUsername("chixu_ldap"))
                .thenReturn(Optional.of(new LdapUser("uid=chixu_ldap,ou=user,dc=ricewines,dc=github,dc=io", "chixu_ldap", EMAIL)));
        when(ldapAuthenticator.authenticate("chixu_ldap", RAW_PASSWORD)).thenReturn(Optional.empty());
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setClientId(CLIENT_ID);
        request.setAccount("chixu_ldap");
        request.setPassword(RAW_PASSWORD);
        AuthException ex = assertThrows(AuthException.class, () -> authService.loginByPassword(request));
        assertEquals("账号或密码错误", ex.getMessage());
    }

    @Test
    void testBindEmailSyncsLdapMail() {
        // 绑定邮箱时同步更新目录条目 mail
        when(ldapDirectory.isEnabled()).thenReturn(true);
        when(emailRepository.findCurrentByUserId(USER_ID)).thenReturn(Optional.empty());
        when(emailRepository.findCurrentByEmail(EMAIL)).thenReturn(Optional.empty());
        when(emailRepository.hasHistory(EMAIL)).thenReturn(false);
        when(verifyCodeService.verifyCode(VerifyScene.EMAIL, EMAIL, "123456")).thenReturn(true);
        AuthUserCredential credential = new AuthUserCredential();
        credential.setUserId(USER_ID);
        credential.setUsername("chixu_ldap");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        authService.bindEmail(USER_ID, EMAIL, "123456");
        verify(ldapDirectory).updateEmail("chixu_ldap", EMAIL);
    }
}
