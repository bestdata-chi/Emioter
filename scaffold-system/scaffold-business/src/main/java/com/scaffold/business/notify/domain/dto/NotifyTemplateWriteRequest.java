package com.scaffold.business.notify.domain.dto;

/**
 * 消息模板新增 / 编辑请求。
 *
 * @param name       模板名称
 * @param type       模板类型：1 短信、2 邮件
 * @param platform   发送平台：aliyun 阿里云短信、tencent 腾讯云短信、mail_163 网易163邮箱、mail_qq QQ邮箱
 * @param templateId 平台模板 ID（短信必填，如阿里云 SMS_123456、腾讯云数字模板 ID）
 * @param signName   短信签名（短信必填）
 * @param subject    邮件主题（邮件必填）
 * @param content    模板内容，占位符格式 ${key}
 * @param params     参数说明 JSON 数组：[{"key":"code","label":"验证码","example":"123456"}]
 * @param status     状态：1 启用、0 停用
 * @param remark     备注
 */
public record NotifyTemplateWriteRequest(
        String name,
        Integer type,
        String platform,
        String templateId,
        String signName,
        String subject,
        String content,
        String params,
        Integer status,
        String remark
) {
}
