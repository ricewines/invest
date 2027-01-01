package io.github.ricewines.sys.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IoUtil;
import freemarker.template.Configuration;
import freemarker.template.TemplateException;
import io.github.ricewines.auth.AuthInterceptor;
import io.github.ricewines.sys.config.InvestConfig;
import io.github.ricewines.sys.constant.EmailSubscriptionTemporal;
import io.github.ricewines.sys.controller.InvestRatioController;
import io.github.ricewines.sys.controller.SseFundController;
import io.github.ricewines.sys.model.InvestRatioMailModel;
import io.github.ricewines.sys.model.InvestRatioMonthlyView;
import io.github.ricewines.sys.model.InvestmentStrategy;
import io.github.ricewines.sys.model.SseFund;
import io.github.ricewines.sys.model.SseFundQueryResponse;
import io.github.ricewines.sys.repository.InvestRatioMonthlyRepository;
import io.github.ricewines.sys.service.InvestRatioService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Record2;
import org.jooq.Result;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.ricewines.sys.model.SubscribeConstant.*;

/// 投资比例
@Slf4j
@Service
@RestController
@AllArgsConstructor
public class InvestRatioServiceImpl implements InvestRatioService, InvestRatioController {

    /// 应用上下文
    private ApplicationContext applicationContext;
    /// chat client builder
    private ChatClient.Builder chatClientBuilder;
    /// freemarker模板
    private Configuration freemarkerConfiguration;
    /// DSL上下文
    private DSLContext dslContext;
    /// 环境
    private Environment environment;
    /// 投资配置
    private InvestConfig investConfig;
    /// 邮件发送者
    private JavaMailSender javaMailSender;
    /// 序列化工具
    private ObjectMapper objectMapper;

    private SseFundController sseFundController;

    /// 月度投资比例推荐仓储（按用户 + 月份存储，保证月内一致）
    private InvestRatioMonthlyRepository investRatioMonthlyRepository;

    /**
     * 加仓和调仓
     */
    @Override
    public void positionAddAndAdjust() {

        log.info("开始执行投资比例提示任务");

        // 调用 AI 生成投资比例策略（与月度推荐接口共用生成逻辑）
        InvestmentStrategy investmentStrategy = generateStrategy();
        try {
            String bizTime = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA));
            InvestRatioMailModel baseModel = InvestRatioMailModel.builder()
                    .bizTime(bizTime)
                    .currencyRatio(formatRatio(investmentStrategy.getCurrencyRatio()))
                    .bondRatio(formatRatio(investmentStrategy.getBondRatio()))
                    .stockRatio(formatRatio(investmentStrategy.getStockRatio()))
                    .commodityRatio(formatRatio(investmentStrategy.getCommodityRatio()))
                    .build();
            String subject = "%s投资比例提示".formatted(LocalDate.now().format(DateTimeFormatter.ofPattern("yy年MM月", Locale.CHINA)));
            String domain = investConfig.getPageConfig().getDomain();

            Result<Record2<String, String>> fetch = dslContext.select(EmailSubscriptionTemporal.EMAIL, EmailSubscriptionTemporal.TOKEN)
                    .from(EmailSubscriptionTemporal.TABLE)
                    .where(EmailSubscriptionTemporal.SUB_TYPE.eq(SUB_TYPE_INVEST_RATIO))
                    .and(EmailSubscriptionTemporal.STATUS.eq(STATUS_ACTIVE))
                    .and(EmailSubscriptionTemporal.VALID_TO.isNull()).fetch();
            List<Map.Entry<String, String>> recipients = new ArrayList<>();
            if (CollUtil.isEmpty(fetch)) {
                recipients.add(new AbstractMap.SimpleEntry<>(investConfig.getMailConfig().getTo(), "sub_default"));
            } else {
                fetch.forEach(n -> recipients.add(new AbstractMap.SimpleEntry<>(
                        n.get(EmailSubscriptionTemporal.EMAIL),
                        n.get(EmailSubscriptionTemporal.TOKEN)
                )));
            }

            for (Map.Entry<String, String> recipient : recipients) {
                String to = recipient.getKey();
                String unsubscribeToken = recipient.getValue();
                InvestRatioMailModel model = InvestRatioMailModel.builder()
                        .bizTime(baseModel.getBizTime())
                        .currencyRatio(baseModel.getCurrencyRatio())
                        .bondRatio(baseModel.getBondRatio())
                        .stockRatio(baseModel.getStockRatio())
                        .commodityRatio(baseModel.getCommodityRatio())
                        .unsubscribeUrl(domain + "/invest-admin-page/config?token=" + unsubscribeToken)
                        .build();
                String emailHtmlContent = FreeMarkerTemplateUtils.processTemplateIntoString(freemarkerConfiguration
                        .getTemplate("invest/email/invest_ratio_mail.ftl"), model);
                MimeMessage mimeMessage = javaMailSender.createMimeMessage();

                MimeMessageHelper mimeMessageHelper = new MimeMessageHelper(mimeMessage, true);
                mimeMessageHelper.setFrom(Objects.requireNonNull(environment.getProperty("spring.mail.username")));
                mimeMessageHelper.setSubject(subject); // 邮件主题（标题） 与htmlContent配合来展示。
                mimeMessageHelper.setText(emailHtmlContent, true); // true表示html格式邮件。第一个参数是邮件正文内容，第二个参数表示是否是html内容。
                mimeMessageHelper.setTo(to); // 收件人邮箱地址。可以多个收件人，用逗号隔开。如："aaa@bbb.com, ccc@ddd.com"

                javaMailSender.send(mimeMessage);
                log.info("邮件发送成功，收件人: {}, 主题: {}", to, subject);
            }
        } catch (IOException | TemplateException | MessagingException e) {
            throw new RuntimeException(e);
        }

    }

    private String formatRatio(Double ratio) {
        if (ratio == null) {
            return "0.00";
        }
        return String.format(Locale.CHINA, "%.2f", ratio * 100);
    }

    /**
     * 每月投资比例推荐（池老师出品）：同一用户同一月份仅生成一次并持久化，月内查询内容一致
     *
     * @param refresh 是否强制重新生成并覆盖本月记录
     * @return 月度推荐视图
     */
    @Override
    public InvestRatioMonthlyView monthlyRecommendation(boolean refresh) {
        // 当前登录用户 ID（鉴权关闭时回退 0，本地开发共用）
        Long userId = currentUserId();
        // 当月月份，格式 yyyy-MM
        String month = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM", Locale.CHINA));
        // 非强制刷新时优先读取本月已存储记录
        if (!refresh) {
            // 命中存储记录直接返回，保证月内推荐内容一致
            Optional<InvestRatioMonthlyRepository.MonthlyRow> existing = investRatioMonthlyRepository.find(userId, month);
            if (existing.isPresent()) {
                log.info("命中月度投资比例推荐存储，userId={}, month={}", userId, month);
                return toMonthlyView(month, existing.get());
            }
        }
        // 调用 AI 生成新策略并序列化存储
        InvestmentStrategy strategy = generateStrategy();
        // 序列化原始 JSON 便于回溯
        String strategyJson = objectMapper.writeValueAsString(strategy);
        // 按用户 + 月份存储（已存在则覆盖更新）
        investRatioMonthlyRepository.upsert(userId, month, strategyJson, strategy);
        log.info("生成本月投资比例推荐并存储，userId={}, month={}", userId, month);
        // 重新查询存储记录组装视图（可拿到真实更新时间）
        Optional<InvestRatioMonthlyRepository.MonthlyRow> saved = investRatioMonthlyRepository.find(userId, month);
        // 存储行存在则转换视图，否则用刚生成的策略对象兜底
        return saved.map(row -> toMonthlyView(month, row))
                .orElseGet(() -> fallbackView(month, strategy));
    }

    /// 调用 AI 生成投资比例策略（邮件任务与月度推荐共用；包级私有便于单测桩入）
    InvestmentStrategy generateStrategy() {
        // 读取投资比例提示词并调用大模型（try-with-resources 自动关闭流）
        try (InputStream inputStream = applicationContext.getResource("classpath:invest/prompt/投资比例提示词.md").getInputStream()) {
            // 流式调用大模型并拼接完整回复
            String aiResult = chatClientBuilder
                    .build()
                    .prompt()
                    .user(IoUtil.readUtf8(inputStream))
                    .stream()
                    .content().toStream()
                    .collect(Collectors.joining());
            // 打印模型回复便于排查
            log.info("AI 回复: {}", aiResult);
            // 解析为投资策略对象
            return objectMapper.readValue(aiResult, InvestmentStrategy.class);
        } catch (IOException e) {
            // 提示词读取失败统一抛运行时异常
            throw new RuntimeException("读取投资比例提示词失败", e);
        }
    }

    /// 从鉴权拦截器写入的请求属性中取当前用户 ID；未启用鉴权（本地开发）时回退 0 号共享用户
    private Long currentUserId() {
        // 请求上下文存在且为 Servlet 请求时读取属性
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            // 读取拦截器写入的用户 ID
            Object userId = attributes.getRequest().getAttribute(AuthInterceptor.USER_ID_ATTRIBUTE);
            // 属性为 Long 时返回
            if (userId instanceof Long id) {
                return id;
            }
        }
        // 兜底：0 号用户（本地未鉴权场景共享）
        return 0L;
    }

    /// 存储行转月度推荐视图（时间格式化为 yyyy-MM-dd HH:mm:ss）
    private InvestRatioMonthlyView toMonthlyView(String month, InvestRatioMonthlyRepository.MonthlyRow row) {
        // 组装视图返回
        return new InvestRatioMonthlyView(month, row.bondRatio(), row.stockRatio(),
                row.currencyRatio(), row.commodityRatio(),
                row.updatedAt() == null ? "" : row.updatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.CHINA)));
    }

    /// 存储行缺失时的兜底视图（直接用刚生成的策略对象）
    private InvestRatioMonthlyView fallbackView(String month, InvestmentStrategy strategy) {
        // 用当前时间作为更新时间
        return new InvestRatioMonthlyView(month, strategy.getBondRatio(), strategy.getStockRatio(),
                strategy.getCurrencyRatio(), strategy.getCommodityRatio(),
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.CHINA)));
    }


    /// 获取上交所基金ETF基金列表
    ///
    /// @return ETF基金列表
    @Bean("invest-ratio/etf-fund-list")
    public Supplier<List<SseFund>> etfFundList() {
        return () -> {
            // 01,02,03,04,05,06,08,09,31,32,33,34,35,36,37,38（05 为货币 ETF）
            String subClass = String.join(",", "01", "02", "03", "04", "05", "06", "08", "09", "31", "32", "33"
                    , "34", "35", "36", "37", "38");
            SseFundQueryResponse sseFundQueryResponse = sseFundController
                    .listFunds(true, 25, 1, "FUND_LIST"
                            , "00", subClass);
            int pageNo = sseFundQueryResponse.getPageHelp().getPageNo();
            int pageCount = sseFundQueryResponse.getPageHelp().getPageCount();
            List<SseFund> sseFunds = sseFundQueryResponse.getResult();
            log.info("获取上交所基金ETF基金列表, pageNo: {}, pageCount: {}, resultSize: {}", pageNo, pageCount, sseFundQueryResponse.getResult().size());
            while (pageNo < pageCount) {
                pageNo++;
                SseFundQueryResponse result = sseFundController
                        .listFunds(true, 25, pageNo, "FUND_LIST"
                                , "00", subClass);
                log.info("获取上交所基金ETF基金列表, pageNo: {}, pageCount: {}, resultSize: {}", pageNo, pageCount, result.getResult().size());
                pageNo = result.getPageHelp().getPageNo();
                pageCount = result.getPageHelp().getPageCount();
                sseFunds.addAll(result.getResult());
            }
            return sseFunds;
        };
    }
}
