package com.scaffold.business.notify.domain.dto;

import java.util.Map;

/**
 * 发送配置保存请求：键为配置项 config_key，值为新值。
 * 密钥类字段提交掩码或空串表示保持不变；环境变量来源的字段不允许覆盖。
 *
 * @param values 配置项键值
 */
public record NotifyConfigUpdateRequest(
        Map<String, String> values
) {
}
