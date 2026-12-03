package com.scaffold.business.notify.service;

import com.scaffold.business.notify.mapper.NotifyConfigMapper;
import com.scaffold.common.exception.BusinessException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 发送配置：短信与邮件的密钥、账号管理。
 * 值存 sys_config；同名环境变量（大写点转下划线）优先，避免生产库中存明文密钥。
 */
@Service
public class NotifyConfigService {
    /** 密钥类字段在查询结果中的掩码，提交该值或空串表示保持不变。 */
    public static final String MASK = "........";

    /** 配置字段定义。envVar 为可选的环境变量名，设置后该字段只读且值以环境变量为准。 */
    public record Field(String key, String name, boolean secret, String envVar, String remark) {
    }

    /** 配置分组定义：key 分组标识，label 展示名，fields 静态字段定义。 */
    public record Group(String key, String label, List<Field> fields) {
    }

    private static final List<Group> GROUPS = buildGroups();

    private static List<Group> buildGroups() {
        List<Group> groups = new ArrayList<>();
        groups.add(new Group("aliyun", "阿里云短信", List.of(
                new Field("notify.sms.aliyun.access-key-id", "AccessKey ID", false, "NOTIFY_SMS_ALIYUN_ACCESS_KEY_ID", "阿里云访问密钥 ID"),
                new Field("notify.sms.aliyun.access-key-secret", "AccessKey Secret", true, "NOTIFY_SMS_ALIYUN_ACCESS_KEY_SECRET", "阿里云访问密钥 Secret"))));
        groups.add(new Group("tencent", "腾讯云短信", List.of(
                new Field("notify.sms.tencent.secret-id", "SecretId", false, "NOTIFY_SMS_TENCENT_SECRET_ID", "腾讯云访问密钥 ID"),
                new Field("notify.sms.tencent.secret-key", "SecretKey", true, "NOTIFY_SMS_TENCENT_SECRET_KEY", "腾讯云访问密钥 Key"),
                new Field("notify.sms.tencent.sdk-app-id", "SmsSdkAppId", false, "NOTIFY_SMS_TENCENT_SDK_APP_ID", "短信应用 ID，在短信控制台创建"))));
        groups.add(new Group("mail_163", "网易 163 邮箱", List.of(
                new Field("notify.mail.mail_163.username", "发件邮箱", false, "NOTIFY_MAIL_MAIL_163_USERNAME", "发件邮箱地址"),
                new Field("notify.mail.mail_163.password", "SMTP 授权码", true, "NOTIFY_MAIL_MAIL_163_PASSWORD", "邮箱设置中开启 SMTP 后生成的授权码，不是登录密码"))));
        groups.add(new Group("mail_qq", "QQ 邮箱", List.of(
                new Field("notify.mail.mail_qq.username", "发件邮箱", false, "NOTIFY_MAIL_MAIL_QQ_USERNAME", "发件邮箱地址"),
                new Field("notify.mail.mail_qq.password", "SMTP 授权码", true, "NOTIFY_MAIL_MAIL_QQ_PASSWORD", "邮箱设置中开启 SMTP 后生成的授权码，不是登录密码"))));
        return groups;
    }

    private final NotifyConfigMapper mapper;

    public NotifyConfigService(NotifyConfigMapper mapper) {
        this.mapper = mapper;
    }

    /** 分组返回配置；密钥类值掩码，环境变量来源的字段标记 fromEnv 且值为掩码。输出 Map 结构供前端消费。 */
    public List<Map<String, Object>> view() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Group group : GROUPS) {
            List<Map<String, Object>> fields = new ArrayList<>();
            for (Field field : group.fields()) {
                String env = envOf(field);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("key", field.key());
                item.put("name", field.name());
                item.put("type", field.secret() ? "password" : "text");
                item.put("value", env != null || field.secret() ? MASK : orEmpty(mapper.selectValue(field.key())));
                item.put("masked", env != null || field.secret());
                item.put("fromEnv", env != null);
                item.put("remark", field.remark());
                fields.add(item);
            }
            Map<String, Object> groupView = new LinkedHashMap<>();
            groupView.put("key", group.key());
            groupView.put("label", group.label());
            groupView.put("fields", fields);
            result.add(groupView);
        }
        return result;
    }

    /** 保存配置；密钥类字段提交掩码或空串表示保持不变；环境变量来源的字段不允许覆盖。 */
    public void update(Map<String, String> values, String operator) {
        if (values == null || values.isEmpty()) throw new BusinessException("没有需要保存的配置");
        for (Group group : GROUPS) {
            for (Field field : group.fields()) {
                if (!values.containsKey(field.key())) continue;
                String value = values.get(field.key());
                if (envOf(field) != null) throw new BusinessException(field.name() + " 由环境变量 " + envOf(field) + " 控制，不能在此修改");
                boolean keep = value == null || value.trim().isEmpty() || value.equals(MASK);
                if (!keep) mapper.upsert(field.key(), field.name(), value.trim(), field.remark(), operator);
            }
        }
    }

    /** 读取生效值：环境变量优先，其次 sys_config，可为空。供发送器使用。 */
    public String resolve(Field field) {
        String env = envOf(field);
        if (env != null && !env.isBlank()) return env;
        return mapper.selectValue(field.key());
    }

    /** 按键名解析配置定义。 */
    public Field fieldOf(String key) {
        for (Group group : GROUPS) {
            for (Field field : group.fields()) {
                if (field.key().equals(key)) return field;
            }
        }
        throw new BusinessException("未知的配置项：" + key);
    }

    private String envOf(Field field) {
        String value = System.getenv(field.envVar());
        return value == null || value.isBlank() ? null : value;
    }

    private String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
