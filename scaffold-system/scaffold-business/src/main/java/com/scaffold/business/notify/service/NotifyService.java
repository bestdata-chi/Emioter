package com.scaffold.business.notify.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.notify.domain.dto.NotifyTemplateTestRequest;
import com.scaffold.business.notify.mapper.NotifyTemplateMapper;
import com.scaffold.business.notify.sender.AliyunSmsSender;
import com.scaffold.business.notify.sender.TencentSmsSender;
import com.scaffold.common.exception.BusinessException;
import jakarta.mail.internet.InternetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 消息发送：模板渲染 + 短信（阿里云 / 腾讯云）+ 邮件（163 / QQ）。
 * 场景动作与模板测试发送共用本服务；每次发送记录日志便于排查。
 */
@Service
public class NotifyService {
    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");
    private static final Pattern PHONE = Pattern.compile("1[3-9]\\d{9}");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    /** 邮件平台固定 SMTP 服务地址，端口统一 465 SSL。 */
    private static final Map<String, String> MAIL_HOSTS = Map.of(
            "mail_163", "smtp.163.com",
            "mail_qq", "smtp.qq.com");

    /** 发送结果：ok 是否成功，message 结果说明（含平台返回码），bizId 平台流水号。 */
    public record SendResult(boolean ok, String message, String bizId) {
    }

    private final NotifyTemplateMapper templateMapper;
    private final NotifyConfigService config;
    private final ObjectMapper json;

    public NotifyService(NotifyTemplateMapper templateMapper, NotifyConfigService config, ObjectMapper json) {
        this.templateMapper = templateMapper;
        this.config = config;
        this.json = json;
    }

    /** 渲染模板内容：用 vars 替换 ${key}，缺参时抛业务异常。 */
    public String render(String content, Map<String, String> vars) {
        Matcher matcher = PLACEHOLDER.matcher(content);
        StringBuilder rendered = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = vars == null ? null : vars.get(key);
            if (value == null) throw new BusinessException("缺少参数值：" + key);
            matcher.appendReplacement(rendered, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }

    /** 测试发送：按模板类型选择通道，校验收件人格式后真实发送一条消息。 */
    public SendResult testSend(Long templateId, NotifyTemplateTestRequest request) {
        Map<String, Object> template = templateMapper.selectById(templateId);
        if (template == null) throw new BusinessException("模板不存在或已删除");
        String recipient = request == null || request.recipient() == null ? "" : request.recipient().trim();
        Map<String, String> vars = request == null || request.params() == null
                ? Map.of() : request.params();
        int type = ((Number) template.get("type")).intValue();
        String platform = (String) template.get("platform");
        if (type == 1) {
            if (!PHONE.matcher(recipient).matches()) throw new BusinessException("请填写正确的 11 位手机号");
            return sendSms(platform, templateId, recipient, vars);
        }
        if (!EMAIL.matcher(recipient).matches()) throw new BusinessException("请填写正确的邮箱地址");
        return sendMail(platform, templateId, recipient, vars);
    }

    /** 短信发送：阿里云 / 腾讯云，按模板平台分发。 */
    public SendResult sendSms(String platform, Long templateId, String phone, Map<String, String> vars) {
        Map<String, Object> template = templateMapper.selectById(templateId);
        if (template == null) throw new BusinessException("模板不存在或已删除");
        String signName = (String) template.get("signName");
        String templateCode = (String) template.get("templateId");
        String content = render((String) template.get("content"), vars);
        SendResult result;
        if ("aliyun".equals(platform)) {
            AliyunSmsSender.SendResult sent = AliyunSmsSender.send(
                    config.resolve(config.fieldOf("notify.sms.aliyun.access-key-id")),
                    config.resolve(config.fieldOf("notify.sms.aliyun.access-key-secret")),
                    phone, signName, templateCode, varsToJson(template, vars));
            result = new SendResult(sent.ok(), sent.message(), sent.bizId());
        } else if ("tencent".equals(platform)) {
            TencentSmsSender.SendResult sent = TencentSmsSender.send(
                    config.resolve(config.fieldOf("notify.sms.tencent.secret-id")),
                    config.resolve(config.fieldOf("notify.sms.tencent.secret-key")),
                    config.resolve(config.fieldOf("notify.sms.tencent.sdk-app-id")),
                    phone, signName, templateCode, paramValuesInOrder(template, vars));
            result = new SendResult(sent.ok(), sent.message(), sent.serialNo());
        } else {
            throw new BusinessException("不支持的短信平台：" + platform);
        }
        log.info("短信发送：templateId={} platform={} phone={} ok={} result={}", templateId, platform, phone, result.ok(), result.message());
        return result;
    }

    /** 邮件发送：163 / QQ，SMTP 465 SSL，发件人即配置的邮箱账号。 */
    public SendResult sendMail(String platform, Long templateId, String to, Map<String, String> vars) {
        Map<String, Object> template = templateMapper.selectById(templateId);
        if (template == null) throw new BusinessException("模板不存在或已删除");
        String host = MAIL_HOSTS.get(platform);
        if (host == null) throw new BusinessException("不支持的邮件平台：" + platform);
        NotifyConfigService.Field usernameField = config.fieldOf("notify.mail." + platform + ".username");
        NotifyConfigService.Field passwordField = config.fieldOf("notify.mail." + platform + ".password");
        String username = config.resolve(usernameField);
        String password = config.resolve(passwordField);
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new BusinessException("邮件账号或授权码未配置，请在消息中心发送配置中填写");
        }
        String subject = render((String) template.get("subject"), vars);
        String content = render((String) template.get("content"), vars);
        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(host);
            sender.setPort(465);
            sender.setUsername(username);
            sender.setPassword(password);
            sender.setDefaultEncoding("UTF-8");
            Properties props = sender.getJavaMailProperties();
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.connectiontimeout", "10000");
            props.put("mail.smtp.timeout", "10000");
            var message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(new InternetAddress(username, username.substring(0, username.indexOf('@'))));
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(content, false);
            sender.send(message);
            log.info("邮件发送：templateId={} platform={} to={} ok", templateId, platform, to);
            return new SendResult(true, "发送成功", null);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("邮件发送失败：templateId={} to={} {}", templateId, to, ex.getMessage());
            return new SendResult(false, "邮件发送失败：" + ex.getMessage(), null);
        }
    }

    /** 阿里云 TemplateParam：以参数说明声明的顺序输出键值 JSON。 */
    private String varsToJson(Map<String, Object> template, Map<String, String> vars) {
        try {
            Map<String, String> ordered = new LinkedHashMap<>();
            for (String key : paramKeys(template)) ordered.put(key, vars.getOrDefault(key, ""));
            return json.writeValueAsString(ordered);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("模板参数序列化失败");
        }
    }

    /** 腾讯云 TemplateParamSet：按参数说明声明顺序输出值列表。 */
    private List<String> paramValuesInOrder(Map<String, Object> template, Map<String, String> vars) {
        List<String> values = new ArrayList<>();
        for (String key : paramKeys(template)) {
            String value = vars.get(key);
            if (value == null) throw new BusinessException("缺少参数值：" + key);
            values.add(value);
        }
        return values;
    }

    /** 模板参数键列表：取参数说明 JSON 的声明顺序；无参数说明时从内容占位符推导。 */
    private List<String> paramKeys(Map<String, Object> template) {
        List<String> keys = new ArrayList<>();
        String params = (String) template.get("params");
        if (params != null && !params.isBlank()) {
            try {
                JsonNode nodes = json.readTree(params);
                nodes.forEach(node -> keys.add(node.path("key").asText()));
            } catch (Exception ex) {
                throw new BusinessException("模板参数说明不是合法 JSON");
            }
        }
        if (keys.isEmpty()) {
            Matcher matcher = PLACEHOLDER.matcher((String) template.get("content"));
            while (matcher.find()) if (!keys.contains(matcher.group(1))) keys.add(matcher.group(1));
        }
        return keys;
    }
}
