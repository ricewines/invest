package io.github.ricewines.auth.ldap;

import cn.hutool.core.util.StrUtil;
import io.github.ricewines.auth.config.AuthProperties;
import io.github.ricewines.auth.exception.AuthException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.naming.AuthenticationException;
import javax.naming.CommunicationException;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.Hashtable;
import java.util.Optional;

/// OpenLDAP 认证器：基于 JDK 自带 JNDI 直接绑定用户 DN 校验密码
///
/// 设计要点：
/// 1. 不引入额外 LDAP 客户端依赖，减少 GraalVM Native 反射面；
/// 2. 直接以 `uid={username},ou=user,...` 绑定，无需管理员账号，避免密码落盘；
/// 3. 空密码直接拒绝，防止 LDAP 协议将空密码当作匿名/未认证绑定而误判成功。
@Slf4j
@Component
@AllArgsConstructor
public class OpenLdapAuthenticator implements LdapAuthenticator {

    /// 认证中心配置
    private final AuthProperties authProperties;

    @Override
    public boolean isEnabled() {
        // 从配置读取 LDAP 开关
        return authProperties.getLdap().isEnabled();
    }

    @Override
    public Optional<String> authenticate(String username, String password) {
        // 未启用或参数为空时直接判定失败，避免无意义网络请求
        if (!isEnabled() || StrUtil.isBlank(username) || StrUtil.isBlank(password)) {
            return Optional.empty();
        }

        // 按模板渲染出用户完整 DN
        String dn = resolveDn(username);
        // 组装 JNDI 环境参数
        Hashtable<String, String> env = buildEnv(dn, password);

        // 使用 try-with-resources 保证连接及时释放
        DirContext context = null;
        try {
            // 以用户身份创建目录上下文，绑定成功即密码正确
            context = new InitialDirContext(env);
            // 绑定成功，返回用户 DN
            return Optional.of(dn);
        } catch (AuthenticationException e) {
            // 用户名或密码错误：返回空结果，由业务层统一提示
            log.warn("LDAP 绑定失败（用户名或密码错误）：username={}", username);
            return Optional.empty();
        } catch (CommunicationException e) {
            // 服务不可达：抛出业务异常提示稍后重试
            log.error("LDAP 服务通信失败：url={}", authProperties.getLdap().getUrl(), e);
            throw new AuthException("LDAP 服务暂不可用，请稍后重试", e);
        } catch (NamingException e) {
            // 其他目录异常：同为认证失败，记录日志便于排查
            log.warn("LDAP 认证异常：username={}, message={}", username, e.getMessage());
            return Optional.empty();
        } finally {
            // 关闭目录上下文，忽略关闭异常
            closeQuietly(context);
        }
    }

    @Override
    public String resolveDn(String username) {
        // 读取 DN 模板，并将占位符 {0} 或 {username} 替换为转义后的用户名
        String pattern = authProperties.getLdap().getUserDnPattern();
        String escaped = escapeDnValue(username);
        // 同时兼容 {0} 与 {username} 两种占位写法
        return pattern.replace("{0}", escaped).replace("{username}", escaped);
    }

    /// 构建 JNDI 环境变量
    private Hashtable<String, String> buildEnv(String dn, String password) {
        // 读取 LDAP 配置
        AuthProperties.Ldap ldap = authProperties.getLdap();
        // 初始化环境表
        Hashtable<String, String> env = new Hashtable<>();
        // 使用 JDK 内置 LDAP 上下文工厂
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        // 支持逗号分隔多个地址（故障转移），JNDI 约定用空格分隔
        env.put(Context.PROVIDER_URL, ldap.getUrl().replace(",", " ").trim());
        // 采用 simple 绑定方式校验用户名密码
        env.put(Context.SECURITY_AUTHENTICATION, "simple");
        // 绑定身份为用户 DN
        env.put(Context.SECURITY_PRINCIPAL, dn);
        // 绑定凭据为明文密码
        env.put(Context.SECURITY_CREDENTIALS, password);
        // 连接超时（毫秒）
        env.put("com.sun.jndi.ldap.connect.timeout", String.valueOf(ldap.getConnectTimeoutMillis()));
        // 读取超时（毫秒）
        env.put("com.sun.jndi.ldap.read.timeout", String.valueOf(ldap.getReadTimeoutMillis()));
        // 返回环境表
        return env;
    }

    /// RFC 4514 DN 值转义：防止用户名中的特殊字符注入目录路径
    private String escapeDnValue(String value) {
        // 空值直接返回
        if (value == null) {
            return "";
        }
        // 对 \ , + " < > ; = 以及首尾空格进行反斜杠转义
        StringBuilder sb = new StringBuilder();
        // 逐字符处理
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            // 命中特殊字符或首尾空格时追加反斜杠
            if (c == '\\' || c == ',' || c == '+' || c == '"' || c == '<' || c == '>' || c == ';' || c == '='
                    || (c == ' ' && (i == 0 || i == value.length() - 1))) {
                sb.append('\\');
            }
            // 追加原字符
            sb.append(c);
        }
        // 返回转义结果
        return sb.toString();
    }

    /// 静默关闭目录上下文
    private void closeQuietly(DirContext context) {
        // 上下文为空则跳过
        if (context == null) {
            return;
        }
        try {
            // 关闭连接释放资源
            context.close();
        } catch (NamingException ignored) {
            // 关闭异常不影响业务结果，直接忽略
        }
    }
}
