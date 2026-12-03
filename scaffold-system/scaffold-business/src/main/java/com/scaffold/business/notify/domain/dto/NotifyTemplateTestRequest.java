package com.scaffold.business.notify.domain.dto;

import java.util.Map;

/**
 * 消息模板测试发送请求。
 *
 * @param recipient 收件人：短信为手机号（国内 11 位或 E.164），邮件为邮箱地址
 * @param params    模板参数值，键为参数键，值将替换内容中的 ${key} 占位符
 */
public record NotifyTemplateTestRequest(
        String recipient,
        Map<String, String> params
) {
}
