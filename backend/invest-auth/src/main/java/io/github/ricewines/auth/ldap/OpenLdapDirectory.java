package io.github.ricewines.auth.ldap;

import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.exception.AuthException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.naming.CommunicationException;
import javax.naming.Context;
import javax.naming.NameAlreadyBoundException;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.ModificationItem;
import javax.naming.directory.SearchControls;
import javax.naming.directory.SearchResult;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Hashtable;
import java.util.List;
import java.util.Optional;

/// OpenLDAP 目录读写实现：基于 JDK JNDI + 管理员绑定，负责用户条目的增查改删（池老师出品）
///
/// 说明：密码以 RFC 2307 `{SSHA}` 摘要写入 userPassword，目录内不落明文。
@Slf4j
@Component
@AllArgsConstructor
public class OpenLdapDirectory implements LdapDirectory {

    /// 认证中心配置
    private final AuthProperties authProperties;

    @Override
    public boolean isEnabled() {
        // 从配置读取 LDAP 开关
        return authProperties.getLdap().isEnabled();
    }

    @Override
    public Optional<LdapUser> findByUsername(String username) {
        // 未启用或参数为空直接返回
        if (!isEnabled() || StrUtil.isBlank(username)) {
            return Optional.empty();
        }
        // 按 uid 精确检索
        return searchOne("(uid=" + escapeFilterValue(username) + ")");
    }

    @Override
    public Optional<LdapUser> findByEmail(String email) {
        // 未启用或参数为空直接返回
        if (!isEnabled() || StrUtil.isBlank(email)) {
            return Optional.empty();
        }
        // 按 mail 精确检索
        return searchOne("(mail=" + escapeFilterValue(email) + ")");
    }

    @Override
    public String createUser(String username, String email, String rawPassword) {
        // 开关校验
        if (!isEnabled()) {
            throw new AuthException("LDAP 认证未启用");
        }
        // 目录侧查重：用户名与邮箱均不允许重复
        if (findByUsername(username).isPresent()) {
            throw new AuthException("用户名已被注册");
        }
        if (StrUtil.isNotBlank(email) && findByEmail(email).isPresent()) {
            throw new AuthException("邮箱已被其他用户绑定");
        }
        DirContext ctx = null;
        try {
            // 以管理员身份绑定目录
            ctx = openAdminContext();
            // 构造 inetOrgPerson 条目属性
            Attributes attrs = new BasicAttributes(true);
            Attribute objectClass = new BasicAttribute("objectClass");
            objectClass.add("top");
            objectClass.add("person");
            objectClass.add("organizationalPerson");
            objectClass.add("inetOrgPerson");
            attrs.put(objectClass);
            attrs.put("uid", username);
            attrs.put("cn", username);
            attrs.put("sn", username);
            if (StrUtil.isNotBlank(email)) {
                attrs.put("mail", email);
            }
            // 密码做 SSHA 摘要后写入
            attrs.put("userPassword", encodeSsha(rawPassword));
            // 计算完整 DN 并创建条目
            String dn = resolveUserDn(username);
            ctx.createSubcontext(dn, attrs);
            log.info("OpenLDAP 已创建用户条目：uid={}, mail={}", username, mask(email));
            return dn;
        } catch (NameAlreadyBoundException e) {
            // 并发创建时由目录唯一性兜底
            throw new AuthException("用户名已被注册");
        } catch (CommunicationException e) {
            // 服务不可达
            log.error("OpenLDAP 服务通信失败：url={}", authProperties.getLdap().getUrl(), e);
            throw new AuthException("LDAP 服务暂不可用，请稍后重试", e);
        } catch (NamingException e) {
            // 其他目录异常统一转为业务异常
            log.error("OpenLDAP 创建用户失败：uid={}, message={}", username, e.getMessage());
            throw new AuthException("LDAP 用户创建失败，请稍后重试", e);
        } finally {
            // 释放连接
            closeQuietly(ctx);
        }
    }

    @Override
    public boolean updatePassword(String username, String rawPassword) {
        // 开关与参数校验
        if (!isEnabled() || StrUtil.isBlank(username)) {
            return false;
        }
        // 先确认条目存在（不存在则交由调用方决定是否补建）
        Optional<LdapUser> existing = findByUsername(username);
        if (existing.isEmpty()) {
            return false;
        }
        DirContext ctx = null;
        try {
            // 以管理员身份绑定目录
            ctx = openAdminContext();
            // 仅替换 userPassword 属性
            Attributes attrs = new BasicAttributes(true);
            attrs.put("userPassword", encodeSsha(rawPassword));
            ctx.modifyAttributes(existing.get().getDn(), DirContext.REPLACE_ATTRIBUTE, attrs);
            log.info("OpenLDAP 已更新用户密码：uid={}", username);
            return true;
        } catch (CommunicationException e) {
            // 服务不可达
            log.error("OpenLDAP 服务通信失败：url={}", authProperties.getLdap().getUrl(), e);
            throw new AuthException("LDAP 服务暂不可用，请稍后重试", e);
        } catch (NamingException e) {
            // 其他目录异常统一转为业务异常
            log.error("OpenLDAP 更新密码失败：uid={}, message={}", username, e.getMessage());
            throw new AuthException("LDAP 用户密码更新失败，请稍后重试", e);
        } finally {
            // 释放连接
            closeQuietly(ctx);
        }
    }

    @Override
    public boolean updateEmail(String username, String email) {
        // 开关与参数校验
        if (!isEnabled() || StrUtil.isBlank(username) || StrUtil.isBlank(email)) {
            return false;
        }
        // 先确认条目存在
        Optional<LdapUser> existing = findByUsername(username);
        if (existing.isEmpty()) {
            return false;
        }
        DirContext ctx = null;
        try {
            // 以管理员身份绑定目录
            ctx = openAdminContext();
            // 读取现有条目属性，决定是否需要补齐对象类与必填属性
            Attributes current = ctx.getAttributes(existing.get().getDn(),
                    new String[]{"objectClass", "cn", "sn", "mail"});
            List<ModificationItem> modifications = new ArrayList<>();
            // 旧条目（如 account/simpleSecurityObject）不允许携带 mail，需要先补齐 inetOrgPerson 对象类链
            if (!hasObjectClass(current, "inetOrgPerson")) {
                modifications.add(new ModificationItem(DirContext.ADD_ATTRIBUTE, new BasicAttribute("objectClass", "person")));
                modifications.add(new ModificationItem(DirContext.ADD_ATTRIBUTE, new BasicAttribute("objectClass", "organizationalPerson")));
                modifications.add(new ModificationItem(DirContext.ADD_ATTRIBUTE, new BasicAttribute("objectClass", "inetOrgPerson")));
                if (current.get("cn") == null) {
                    modifications.add(new ModificationItem(DirContext.ADD_ATTRIBUTE, new BasicAttribute("cn", username)));
                }
                if (current.get("sn") == null) {
                    modifications.add(new ModificationItem(DirContext.ADD_ATTRIBUTE, new BasicAttribute("sn", username)));
                }
            }
            // mail 不存在则新增，存在则替换
            Attribute mailAttr = current.get("mail");
            if (mailAttr == null || mailAttr.size() == 0) {
                modifications.add(new ModificationItem(DirContext.ADD_ATTRIBUTE, new BasicAttribute("mail", email)));
            } else {
                modifications.add(new ModificationItem(DirContext.REPLACE_ATTRIBUTE, new BasicAttribute("mail", email)));
            }
            // 一次性提交全部修改
            ctx.modifyAttributes(existing.get().getDn(), modifications.toArray(new ModificationItem[0]));
            log.info("OpenLDAP 已更新用户邮箱：uid={}, mail={}", username, mask(email));
            return true;
        } catch (CommunicationException e) {
            // 服务不可达
            log.error("OpenLDAP 服务通信失败：url={}", authProperties.getLdap().getUrl(), e);
            throw new AuthException("LDAP 服务暂不可用，请稍后重试", e);
        } catch (NamingException e) {
            // 其他目录异常统一转为业务异常
            log.error("OpenLDAP 更新邮箱失败：uid={}, message={}", username, e.getMessage());
            throw new AuthException("LDAP 用户邮箱更新失败，请稍后重试", e);
        } finally {
            // 释放连接
            closeQuietly(ctx);
        }
    }

    @Override
    public boolean deleteUser(String username) {
        // 开关与参数校验
        if (!isEnabled() || StrUtil.isBlank(username)) {
            return false;
        }
        // 先确认条目存在
        Optional<LdapUser> existing = findByUsername(username);
        if (existing.isEmpty()) {
            return false;
        }
        DirContext ctx = null;
        try {
            // 以管理员身份绑定目录
            ctx = openAdminContext();
            // 删除条目
            ctx.destroySubcontext(existing.get().getDn());
            log.info("OpenLDAP 已删除用户条目：uid={}", username);
            return true;
        } catch (CommunicationException e) {
            // 服务不可达
            log.error("OpenLDAP 服务通信失败：url={}", authProperties.getLdap().getUrl(), e);
            throw new AuthException("LDAP 服务暂不可用，请稍后重试", e);
        } catch (NamingException e) {
            // 删除失败记录日志并视为未删除，由上层事务回滚
            log.error("OpenLDAP 删除用户失败：uid={}, message={}", username, e.getMessage());
            return false;
        } finally {
            // 释放连接
            closeQuietly(ctx);
        }
    }

    /// 检索单个条目
    private Optional<LdapUser> searchOne(String filter) {
        DirContext ctx = null;
        try {
            // 以管理员身份绑定目录
            ctx = openAdminContext();
            // 在用户父节点下做子树检索
            SearchControls controls = new SearchControls();
            controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
            controls.setReturningAttributes(new String[]{"uid", "mail"});
            NamingEnumeration<SearchResult> results = ctx.search(
                    authProperties.getLdap().getUserBaseDn(), filter, controls);
            if (!results.hasMore()) {
                return Optional.empty();
            }
            // 取第一条匹配结果
            SearchResult result = results.next();
            Attributes attrs = result.getAttributes();
            Object uid = attrs.get("uid") == null ? null : attrs.get("uid").get();
            Object mail = attrs.get("mail") == null ? null : attrs.get("mail").get();
            return Optional.of(new LdapUser(
                    result.getNameInNamespace(),
                    uid == null ? null : String.valueOf(uid),
                    mail == null ? null : String.valueOf(mail)));
        } catch (CommunicationException e) {
            // 服务不可达
            log.error("OpenLDAP 服务通信失败：url={}", authProperties.getLdap().getUrl(), e);
            throw new AuthException("LDAP 服务暂不可用，请稍后重试", e);
        } catch (NamingException e) {
            // 检索异常记录日志后按不存在处理
            log.warn("OpenLDAP 检索异常：filter={}, message={}", filter, e.getMessage());
            return Optional.empty();
        } finally {
            // 释放连接
            closeQuietly(ctx);
        }
    }

    /// 判断条目是否包含指定对象类（忽略大小写）
    private boolean hasObjectClass(Attributes attrs, String objectClass) throws NamingException {
        Attribute attribute = attrs.get("objectClass");
        if (attribute == null) {
            return false;
        }
        NamingEnumeration<?> values = attribute.getAll();
        while (values.hasMore()) {
            Object value = values.next();
            if (value != null && objectClass.equalsIgnoreCase(String.valueOf(value))) {
                return true;
            }
        }
        return false;
    }

    /// 将用户名按配置模板渲染为完整 DN
    private String resolveUserDn(String username) {
        String pattern = authProperties.getLdap().getUserDnPattern();
        return pattern.replace("{0}", username).replace("{username}", username);
    }

    /// 以管理员身份创建目录上下文
    private DirContext openAdminContext() throws NamingException {
        AuthProperties.Ldap ldap = authProperties.getLdap();
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        env.put(Context.PROVIDER_URL, ldap.getUrl().replace(",", " ").trim());
        env.put(Context.SECURITY_AUTHENTICATION, "simple");
        env.put(Context.SECURITY_PRINCIPAL, ldap.getAdminDn());
        env.put(Context.SECURITY_CREDENTIALS, ldap.getAdminPassword());
        env.put("com.sun.jndi.ldap.connect.timeout", String.valueOf(ldap.getConnectTimeoutMillis()));
        env.put("com.sun.jndi.ldap.read.timeout", String.valueOf(ldap.getReadTimeoutMillis()));
        return new InitialDirContext(env);
    }

    /// RFC 4515 过滤器值转义：防止特殊字符破坏检索表达式
    static String escapeFilterValue(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\5c");
                case '*' -> sb.append("\\2a");
                case '(' -> sb.append("\\28");
                case ')' -> sb.append("\\29");
                case '\0' -> sb.append("\\00");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /// RFC 2307 SSHA 摘要：{SSHA} + Base64(SHA-1(password + 8 字节随机盐) + 盐)
    static String encodeSsha(String rawPassword) {
        byte[] salt = new byte[8];
        new SecureRandom().nextBytes(salt);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(rawPassword.getBytes(StandardCharsets.UTF_8));
            digest.update(salt);
            byte[] hash = digest.digest();
            byte[] combined = new byte[hash.length + salt.length];
            System.arraycopy(hash, 0, combined, 0, hash.length);
            System.arraycopy(salt, 0, combined, hash.length, salt.length);
            return "{SSHA}" + Base64.getEncoder().encodeToString(combined);
        } catch (NoSuchAlgorithmException e) {
            // JDK 必然内置 SHA-1，此处仅做编译兜底
            throw new IllegalStateException("SHA-1 不可用", e);
        }
    }

    /// 静默关闭目录上下文
    private void closeQuietly(DirContext context) {
        if (context == null) {
            return;
        }
        try {
            context.close();
        } catch (NamingException ignored) {
            // 关闭异常不影响业务结果
        }
    }

    /// 邮箱脱敏：保留前3位与后2位
    private String mask(String value) {
        if (StrUtil.isBlank(value) || value.length() <= 5) {
            return "***";
        }
        return value.substring(0, 3) + "***" + value.substring(value.length() - 2);
    }
}
