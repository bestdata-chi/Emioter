package com.scaffold.business.scene.engine;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/** 触发引擎使用的场景结构：由数据库行装配，供规则评估与动作执行复用。 */
public final class SceneFlow {
    private SceneFlow() {
    }

    public record Condition(long id, String type, Long deviceId, Long thingModelId, String operator,
            BigDecimal threshold, BigDecimal threshold2, String cron) {

        public static Condition of(Map<String, Object> row) {
            return new Condition(
                    ((Number) row.get("id")).longValue(),
                    (String) row.get("conditionType"),
                    asLong(row.get("deviceId")),
                    asLong(row.get("thingModelId")),
                    (String) row.get("operator"),
                    asDecimal(row.get("thresholdValue")),
                    asDecimal(row.get("thresholdValue2")),
                    (String) row.get("timerCron"));
        }
    }

    public record Action(long id, String type, int delaySeconds, Long templateId, String recipient,
            String contentVars, Long deviceId, String commandPayload, Integer alarmLevel, String content) {

        public static Action of(Map<String, Object> row) {
            Object delay = row.get("delaySeconds");
            Object level = row.get("alarmLevel");
            return new Action(
                    ((Number) row.get("id")).longValue(),
                    (String) row.get("actionType"),
                    delay == null ? 0 : ((Number) delay).intValue(),
                    asLong(row.get("templateId")),
                    (String) row.get("recipient"),
                    (String) row.get("contentVars"),
                    asLong(row.get("deviceId")),
                    (String) row.get("commandPayload"),
                    level == null ? null : ((Number) level).intValue(),
                    (String) row.get("content"));
        }
    }

    public record LoadedScene(long id, String name, String triggerMode, int silentSeconds,
            LocalTime start, LocalTime end, List<Condition> conditions, List<Action> actions) {
    }

    private static Long asLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static BigDecimal asDecimal(Object value) {
        if (value == null) return null;
        if (value instanceof BigDecimal decimal) return decimal;
        return new BigDecimal(value.toString());
    }
}
