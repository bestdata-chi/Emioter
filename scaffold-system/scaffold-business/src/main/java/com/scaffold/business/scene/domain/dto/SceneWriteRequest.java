package com.scaffold.business.scene.domain.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 场景新增 / 编辑请求：场景、条件、动作整树提交。
 *
 * @param name                场景名称
 * @param description         场景描述
 * @param triggerMode         触发逻辑：any 任一条件满足、all 全部条件满足
 * @param enabled             启停：1 启用、0 停用
 * @param effectiveStartTime  生效开始时刻 HH:mm:ss，可空为全天
 * @param effectiveEndTime    生效结束时刻 HH:mm:ss，可空为全天
 * @param silentSeconds       触发静默期秒数，0 不静默
 * @param conditions          条件列表
 * @param actions             动作列表
 */
public record SceneWriteRequest(
        String name,
        String description,
        String triggerMode,
        Integer enabled,
        String effectiveStartTime,
        String effectiveEndTime,
        Integer silentSeconds,
        List<ConditionItem> conditions,
        List<ActionItem> actions
) {

    /**
     * 条件项。
     *
     * @param conditionType   条件类型：DEVICE_ONLINE/DEVICE_OFFLINE/PROPERTY_REPORT/PROPERTY_VALUE/TIMER
     * @param deviceId        设备 ID（设备与测值类条件必填）
     * @param thingModelId    顶级物模型 ID（测值类条件必填）
     * @param operator        比较操作符：gt/gte/lt/lte/eq/ne/between/between_out
     * @param thresholdValue  比较阈值；区间条件为下限
     * @param thresholdValue2 区间条件上限
     * @param durationSeconds 持续满足时长秒
     * @param timerCron       定时条件 cron 表达式
     * @param sort            显示顺序
     */
    public record ConditionItem(
            String conditionType,
            Long deviceId,
            Long thingModelId,
            String operator,
            BigDecimal thresholdValue,
            BigDecimal thresholdValue2,
            Integer durationSeconds,
            String timerCron,
            Integer sort
    ) {
    }

    /**
     * 动作项。
     *
     * @param actionType     动作类型：NOTIFY_SMS/NOTIFY_EMAIL/NOTIFY_WS/CREATE_ALARM/DEVICE_DOWNLINK
     * @param delaySeconds   延时执行秒数，0 立即
     * @param templateId     引用的消息模板 ID（短信/邮件动作必填）
     * @param recipient      收件人：手机号或邮箱
     * @param contentVars    模板参数值，键为参数键（短信/邮件动作）
     * @param deviceId       下行目标设备 ID（下行动作必填）
     * @param commandPayload 下行命令内容
     * @param alarmLevel     告警等级：1 提示、2 一般、3 重要（告警动作必填）
     * @param content        内容模板，支持 ${key} 占位符（站内推送/告警动作必填）
     * @param sort           执行顺序
     */
    public record ActionItem(
            String actionType,
            Integer delaySeconds,
            Long templateId,
            String recipient,
            Map<String, String> contentVars,
            Long deviceId,
            String commandPayload,
            Integer alarmLevel,
            String content,
            Integer sort
    ) {
    }
}
