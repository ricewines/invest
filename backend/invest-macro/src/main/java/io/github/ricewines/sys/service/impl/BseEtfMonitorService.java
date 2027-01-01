// @author 池老师
package io.github.ricewines.sys.service.impl;

import io.github.ricewines.sys.controller.BseEtfClient;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// 北交所 ETF 监测服务（池老师出品）
///
/// <p>核查结论（2027-01-01）：北交所官网产品栏目仅有股票与债券，尚无 ETF 产品；
/// 证监会 2026-10 表示「稳步推出北证50ETF」。因此本服务每日定时监测北交所官方产品栏目与证券列表，
/// 一旦出现 ETF 产品，立即通过管理员邮箱发送告警邮件，并用 Redis 标记避免重复告警。</p>
@Slf4j
@Service
@RestController
@RequiredArgsConstructor
public class BseEtfMonitorService {

    /// 北交所产品页面地址
    private static final String PRODUCT_URL = "https://www.bse.cn/nq/listedcompany.html";
    /// 证券级别：T
    private static final String TYPE_JB = "T";
    /// 市场层级：2 表示北交所
    private static final String MARKET_LEVEL = "2";
    /// 最大扫描页数保护
    private static final int MAX_PAGES = 100;
    /// 告警去重 Redis key 前缀（TTL 7 天）
    private static final String ALERTED_KEY_PREFIX = "invest:bse:etf:alerted:";
    /// 告警去重标记有效期
    private static final Duration ALERTED_TTL = Duration.ofDays(7);
    /// 匹配产品栏目中的 ETF 入口
    private static final Pattern ETF_LINK = Pattern.compile("(?is)(?:title|href)=[\"'][^\"']*ETF[^\"']*[\"']");

    /// 北交所官网直连客户端
    private final BseEtfClient bseEtfClient;
    /// 邮件发送器
    private final JavaMailSender javaMailSender;
    /// Redis 模板（告警去重）
    private final StringRedisTemplate redisTemplate;
    /// JSON 解析器（用于解析 JSONP 报文）
    private final ObjectMapper objectMapper;
    /// 环境变量读取（发件人）
    private final Environment environment;

    /// 管理员收件邮箱（可通过 INVEST_ADMIN_EMAIL 覆盖，默认与发件邮箱相同）
    @Value("${invest.bse.etf.admin-email:qazcxh@163.com}")
    private String adminEmail;

    /// 最近一次监测时间
    private volatile LocalDateTime lastCheckAt;
    /// 最近一次监测结果
    private volatile List<FoundEtf> lastResult = List.of();

    /// 每日 09:00（Asia/Shanghai）自动监测北交所是否出现 ETF
    @Scheduled(cron = "${invest.bse.etf.monitor-cron:0 0 9 * * *}", zone = "Asia/Shanghai")
    public void scheduledMonitor() {
        monitor();
    }

    /// 手动触发监测接口（鉴权后可用，便于运维核验）
    ///
    /// @return 本次监测发现的 ETF 列表
    @GetMapping("/market/bse-etf-check")
    public List<FoundEtf> monitor() {
        // 执行官方数据源核查
        List<FoundEtf> found = check();
        // 记录监测时间与结果
        lastCheckAt = LocalDateTime.now();
        lastResult = found;
        // 未发现 ETF 时仅记录日志，不发邮件
        if (found.isEmpty()) {
            log.info("北交所 ETF 监测完成：暂未发现 ETF 产品");
            return found;
        }
        log.warn("北交所 ETF 监测发现 {} 条 ETF 线索，开始处理管理员邮件告警", found.size());
        // 逐条判断是否为新发现，并发送告警邮件
        for (FoundEtf etf : found) {
            // 用证券代码（或来源标识）作为去重键
            String dedupeKey = ALERTED_KEY_PREFIX + (etf.code().isBlank() ? "product-column" : etf.code());
            // 已告警过的跳过，避免重复打扰
            if (hasAlerted(dedupeKey)) {
                log.info("北交所 ETF 已告警过，跳过：{}", etf.name());
                continue;
            }
            // 发送管理员告警邮件
            sendAdminAlert(etf);
            // 写入 Redis 去重标记（失败不影响本次告警）
            markAlerted(dedupeKey);
        }
        return found;
    }

    /// 最近一次监测时间（供运维查看）
    public LocalDateTime getLastCheckAt() {
        return lastCheckAt;
    }

    /// 最近一次监测结果（供运维查看）
    public List<FoundEtf> getLastResult() {
        return lastResult;
    }

    /// 核查北交所官方产品栏目与证券列表，返回发现的 ETF 线索
    public List<FoundEtf> check() {
        // 按代码/来源去重保序收集
        Map<String, FoundEtf> result = new LinkedHashMap<>();
        // 检查 1：产品栏目是否新增 ETF 入口
        try {
            // 读取北交所产品页面 HTML
            String html = bseEtfClient.productPage();
            // 若出现 ETF 相关栏目链接，记录线索
            if (html != null && ETF_LINK.matcher(html).find()) {
                // 用来源标识作为去重键
                result.put("product-column", new FoundEtf("", "北交所官网产品栏目出现 ETF 入口", PRODUCT_URL));
            }
        } catch (Exception e) {
            // 官网短暂不可达时不阻断证券列表检查
            log.warn("读取北交所产品栏目失败，错误：{}", e.getMessage());
        }
        // 检查 2：扫描北交所证券列表中的 ETF 简称
        try {
            // 获取首页 JSONP 报文并解析
            JsonNode first = parseJsonp(bseEtfClient.securities(0, TYPE_JB, MARKET_LEVEL, "", "xxzqdm", "asc"));
            // 空报文保护
            if (first != null) {
                // 提取证券总页数
                int totalPages = first.path("totalPages").asInt(1);
                // 扫描首页行
                collectEtfRows(first, result);
                // 逐页扫描剩余证券（最多 MAX_PAGES 页）
                for (int page = 1; page < Math.min(totalPages, MAX_PAGES); page++) {
                    // 拉取当前页并解析
                    JsonNode node = parseJsonp(bseEtfClient.securities(page, TYPE_JB, MARKET_LEVEL, "", "xxzqdm", "asc"));
                    // 追加当前页 ETF 行
                    collectEtfRows(node, result);
                }
            }
        } catch (Exception e) {
            // 证券列表接口异常时仅记录日志，不误发告警邮件
            log.warn("扫描北交所证券列表失败，错误：{}", e.getMessage());
        }
        // 返回有序结果
        return List.copyOf(result.values());
    }

    /// 从证券列表页 JSON 节点中筛选简称含 ETF 的证券
    private void collectEtfRows(JsonNode node, Map<String, FoundEtf> result) {
        // 空节点保护
        if (node == null) {
            return;
        }
        // 遍历 content 数组（Java 8 Stream）
        node.path("content").forEach(row -> {
            // 提取证券代码与简称
            String code = row.path("xxzqdm").asString("");
            String name = row.path("xxzqjc").asString("");
            // 简称含 ETF 即视为发现（大小写不敏感）
            if (name.toUpperCase(Locale.ROOT).contains("ETF")) {
                // 按代码去重记录
                result.putIfAbsent(code, new FoundEtf(code, name, PRODUCT_URL + "?companyCode=" + code));
            }
        });
    }

    /// 解析北交所 JSONP 响应（形如 null([...]) 或 callback([...])）为 JSON 数组首元素
    private JsonNode parseJsonp(String raw) {
        // 空响应保护
        if (raw == null || raw.isBlank()) {
            return null;
        }
        // 截取第一个 '(' 与最后一个 ')' 之间的 JSON 载荷
        int start = raw.indexOf('(');
        int end = raw.lastIndexOf(')');
        // 若非 JSONP 则直接按 JSON 解析
        String json = (start >= 0 && end > start) ? raw.substring(start + 1, end) : raw;
        // 解析 JSON 数组并取首元素
        JsonNode array = objectMapper.readTree(json);
        return array.isArray() && !array.isEmpty() ? array.get(0) : null;
    }

    /// 查询 Redis 是否已对该 ETF 告警过
    private boolean hasAlerted(String key) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key));
        } catch (Exception e) {
            // Redis 不可用时按未告警处理，保证告警不丢失
            log.warn("查询北交所 ETF 告警去重标记失败，错误：{}", e.getMessage());
            return false;
        }
    }

    /// 写入 Redis 告警去重标记（7 天）
    private void markAlerted(String key) {
        try {
            redisTemplate.opsForValue().set(key, "1", ALERTED_TTL);
        } catch (Exception e) {
            // Redis 异常仅记录日志
            log.warn("写入北交所 ETF 告警去重标记失败，错误：{}", e.getMessage());
        }
    }

    /// 向管理员邮箱发送北交所 ETF 告警邮件
    private void sendAdminAlert(FoundEtf etf) {
        try {
            // 构造邮件消息
            MimeMessage message = javaMailSender.createMimeMessage();
            // 使用 HTML 格式邮件助手
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            // 发件人取邮件配置账号
            helper.setFrom(environment.getProperty("spring.mail.username", "qazcxh@163.com"));
            // 管理员收件人
            helper.setTo(adminEmail);
            // 邮件主题
            helper.setSubject("【invest 监测告警】北交所出现 ETF 产品：" + etf.name());
            // 邮件正文（含代码、名称、监测时间、官方来源）
            String html = "<div style='font-family:sans-serif;line-height:1.7'>"
                    + "<h3>北交所 ETF 监测告警</h3>"
                    + "<p>监测时间：" + LocalDateTime.now() + "</p>"
                    + "<p>发现产品：" + etf.name() + (etf.code().isBlank() ? "" : "（" + etf.code() + "）") + "</p>"
                    + "<p>官方来源：<a href='" + etf.source() + "'>" + etf.source() + "</a></p>"
                    + "<p>请在 invest 服务中接入北交所 ETF 数据源，并纳入债券/股票/货币/商品四大类分类。</p>"
                    + "<p style='color:#888'>池老师出品</p></div>";
            helper.setText(html, true);
            // 发送邮件
            javaMailSender.send(message);
            log.info("北交所 ETF 告警邮件发送成功，收件人：{}，产品：{}", adminEmail, etf.name());
        } catch (MessagingException | RuntimeException e) {
            // 邮件发送失败仅记录错误，不影响定时任务后续运行
            log.error("北交所 ETF 告警邮件发送失败，收件人：{}，产品：{}", adminEmail, etf.name(), e);
        }
    }

    /// 发现的 ETF 线索
    public record FoundEtf(String code, String name, String source) {
    }
}
