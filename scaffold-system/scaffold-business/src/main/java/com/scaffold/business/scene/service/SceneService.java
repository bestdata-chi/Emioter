package com.scaffold.business.scene.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.notify.mapper.NotifyTemplateMapper;
import com.scaffold.business.scene.domain.dto.SceneWriteRequest;
import com.scaffold.business.scene.engine.SceneChanged;
import com.scaffold.business.scene.mapper.SceneMapper;
import com.scaffold.business.thingmodel.mapper.ThingModelMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.scaffold.system.domain.vo.IdResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SceneService {
    private static final Set<String> CONDITION_TYPES = Set.of("DEVICE_ONLINE", "DEVICE_OFFLINE", "PROPERTY_REPORT", "PROPERTY_VALUE", "TIMER");
    private static final Set<String> OPERATORS = Set.of("gt", "gte", "lt", "lte", "eq", "ne", "between", "between_out");
    private static final Set<String> ACTION_TYPES = Set.of("NOTIFY_SMS", "NOTIFY_EMAIL", "NOTIFY_WS", "CREATE_ALARM", "DEVICE_DOWNLINK");

    private final SceneMapper mapper;
    private final DeviceMapper deviceMapper;
    private final ThingModelMapper thingModelMapper;
    private final NotifyTemplateMapper notifyTemplateMapper;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;

    public SceneService(SceneMapper mapper, DeviceMapper deviceMapper, ThingModelMapper thingModelMapper,
            NotifyTemplateMapper notifyTemplateMapper, ObjectMapper json, ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.deviceMapper = deviceMapper;
        this.thingModelMapper = thingModelMapper;
        this.notifyTemplateMapper = notifyTemplateMapper;
        this.json = json;
        this.events = events;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, Integer enabled) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        long total = mapper.count(keyword, enabled);
        return PageResult.of(mapper.selectPage(keyword, enabled, (pageNum - 1) * pageSize, pageSize),
                total, pageNum, pageSize);
    }

    public String export(String keyword, Integer enabled) {
        List<List<Object>> rows = mapper.selectPage(keyword, enabled, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("name"), row.get("description"), triggerModeLabel(row.get("triggerMode")),
                        ((Number) row.get("enabled")).intValue() == 1 ? "启用" : "停用",
                        effectiveLabel(row), row.get("silentSeconds"), row.get("conditionCount"),
                        row.get("actionCount"), row.get("lastTriggeredAt"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("场景名称", "描述", "触发逻辑", "状态", "生效时段", "静默期秒数", "条件数", "动作数", "最近触发", "创建时间"), rows);
    }

    private String triggerModeLabel(Object mode) {
        return "all".equals(mode) ? "全部条件满足" : "任一条件满足";
    }

    private String effectiveLabel(Map<String, Object> row) {
        Object start = row.get("effectiveStartTime");
        Object end = row.get("effectiveEndTime");
        return start == null || end == null ? "全天" : start + " - " + end;
    }

    /** 场景详情：主信息 + 条件列表 + 动作列表；模板参数值 JSON 还原为对象。 */
    public Map<String, Object> detail(Long id) {
        Map<String, Object> scene = mapper.selectById(id);
        if (scene == null) throw new BusinessException("场景不存在或已删除");
        List<Map<String, Object>> conditions = new ArrayList<>(mapper.selectConditions(id));
        List<Map<String, Object>> actions = new ArrayList<>(mapper.selectActions(id));
        for (Map<String, Object> action : actions) {
            Object vars = action.remove("contentVars");
            if (vars instanceof String text && !text.isBlank()) {
                try {
                    action.put("contentVars", json.readValue(text, Map.class));
                } catch (Exception ex) {
                    action.put("contentVars", Map.of());
                }
            } else {
                action.put("contentVars", Map.of());
            }
        }
        Map<String, Object> result = new LinkedHashMap<>(scene);
        result.put("conditions", conditions);
        result.put("actions", actions);
        return result;
    }

    @Transactional
    public IdResponse create(SceneWriteRequest request) {
        Map<String, Object> row = validated(request);
        mapper.insert(row, operator());
        long sceneId = ((Number) row.get("id")).longValue();
        saveChildren(sceneId, request);
        events.publishEvent(new SceneChanged(sceneId));
        return new IdResponse(sceneId);
    }

    @Transactional
    public void update(Long id, SceneWriteRequest request) {
        Map<String, Object> row = validated(request);
        if (mapper.update(id, row, operator()) == 0) throw new BusinessException("场景不存在或已删除");
        mapper.deleteConditions(id);
        mapper.deleteActions(id);
        saveChildren(id, request);
        events.publishEvent(new SceneChanged(id));
    }

    @Transactional
    public void delete(Long id) {
        if (mapper.softDelete(id, operator()) == 0) throw new BusinessException("场景不存在或已删除");
        events.publishEvent(new SceneChanged(id));
    }

    @Transactional
    public void toggle(Long id, int enabled) {
        if (mapper.updateEnabled(id, enabled, operator()) == 0) throw new BusinessException("场景不存在或已删除");
        events.publishEvent(new SceneChanged(id));
    }

    private void saveChildren(long sceneId, SceneWriteRequest request) {
        for (SceneWriteRequest.ConditionItem condition : request.conditions()) {
            Map<String, Object> row = conditionRow(sceneId, condition);
            mapper.insertCondition(row, operator());
        }
        for (SceneWriteRequest.ActionItem action : request.actions()) {
            Map<String, Object> row = actionRow(sceneId, action);
            mapper.insertAction(row, operator());
        }
    }

    private Map<String, Object> validated(SceneWriteRequest request) {
        if (request == null) throw new BusinessException("场景信息不能为空");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", required(request.name(), "场景名称", 100));
        row.put("description", optional(request.description(), "场景描述", 500));
        String triggerMode = request.triggerMode() == null ? "any" : request.triggerMode();
        if (!"any".equals(triggerMode) && !"all".equals(triggerMode)) throw new BusinessException("触发逻辑无效");
        row.put("triggerMode", triggerMode);
        if (request.enabled() != null && request.enabled() != 0 && request.enabled() != 1) throw new BusinessException("启停状态无效");
        row.put("enabled", request.enabled() == null ? 0 : request.enabled());
        row.put("effectiveStartTime", validateEffective(request.effectiveStartTime(), request.effectiveEndTime(), true));
        row.put("effectiveEndTime", validateEffective(request.effectiveStartTime(), request.effectiveEndTime(), false));
        int silent = request.silentSeconds() == null ? 0 : request.silentSeconds();
        if (silent < 0 || silent > 86400) throw new BusinessException("静默期须在 0 到 86400 秒之间");
        row.put("silentSeconds", silent);
        if (request.conditions() == null || request.conditions().isEmpty()) throw new BusinessException("请至少配置一个触发条件");
        if (request.actions() == null || request.actions().isEmpty()) throw new BusinessException("请至少配置一个执行动作");
        return row;
    }

    /** 生效时段：两者都填或都不填，格式 HH:mm，开始须早于结束。 */
    private String validateEffective(String start, String end, boolean wantStart) {
        boolean hasStart = start != null && !start.isBlank();
        boolean hasEnd = end != null && !end.isBlank();
        if (hasStart != hasEnd) throw new BusinessException("生效时段需同时填写开始与结束，或都留空表示全天");
        if (!hasStart) return null;
        String s = start.trim();
        String e = end.trim();
        if (!s.matches("\\d{2}:\\d{2}") || !e.matches("\\d{2}:\\d{2}")) throw new BusinessException("生效时刻格式须为 HH:mm");
        if (s.compareTo(e) >= 0) throw new BusinessException("生效开始时刻须早于结束时刻");
        return (wantStart ? s : e) + ":00";
    }

    private Map<String, Object> conditionRow(long sceneId, SceneWriteRequest.ConditionItem condition) {
        if (condition == null) throw new BusinessException("触发条件不能为空");
        String type = required(condition.conditionType(), "条件类型", 24);
        if (!CONDITION_TYPES.contains(type)) throw new BusinessException("条件类型无效：" + type);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sceneId", sceneId);
        row.put("conditionType", type);
        row.put("operator", null);
        row.put("thresholdValue", null);
        row.put("thresholdValue2", null);
        row.put("durationSeconds", null);
        row.put("timerCron", null);
        row.put("thingModelId", null);
        switch (type) {
            case "DEVICE_ONLINE", "DEVICE_OFFLINE" -> row.put("deviceId", requireDevice(condition.deviceId()));
            case "PROPERTY_REPORT" -> {
                row.put("deviceId", requireDevice(condition.deviceId()));
                row.put("thingModelId", requireThingModel(condition.thingModelId()));
            }
            case "PROPERTY_VALUE" -> {
                row.put("deviceId", requireDevice(condition.deviceId()));
                row.put("thingModelId", requireThingModel(condition.thingModelId()));
                String operator = required(condition.operator(), "比较操作符", 16);
                if (!OPERATORS.contains(operator)) throw new BusinessException("比较操作符无效：" + operator);
                row.put("operator", operator);
                if (condition.thresholdValue() == null) throw new BusinessException("请填写比较阈值");
                row.put("thresholdValue", condition.thresholdValue());
                if ("between".equals(operator) || "between_out".equals(operator)) {
                    if (condition.thresholdValue2() == null) throw new BusinessException("区间条件须填写上下限两个阈值");
                    if (condition.thresholdValue().compareTo(condition.thresholdValue2()) >= 0) {
                        throw new BusinessException("区间下限须小于上限");
                    }
                    row.put("thresholdValue2", condition.thresholdValue2());
                }
            }
            case "TIMER" -> {
                String cron = required(condition.timerCron(), "定时表达式", 64);
                try {
                    CronExpression.parse(cron);
                } catch (IllegalArgumentException ex) {
                    throw new BusinessException("定时表达式无效：" + cron);
                }
                row.put("timerCron", cron);
            }
            default -> throw new BusinessException("条件类型无效：" + type);
        }
        row.put("durationSeconds", normalizeDuration(condition.durationSeconds()));
        int sort = condition.sort() == null ? 0 : condition.sort();
        if (sort < 0 || sort > 999) throw new BusinessException("条件顺序须在 0 到 999 之间");
        row.put("sort", sort);
        return row;
    }

    private Map<String, Object> actionRow(long sceneId, SceneWriteRequest.ActionItem action) {
        if (action == null) throw new BusinessException("执行动作不能为空");
        String type = required(action.actionType(), "动作类型", 24);
        if (!ACTION_TYPES.contains(type)) throw new BusinessException("动作类型无效：" + type);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sceneId", sceneId);
        row.put("actionType", type);
        int delay = action.delaySeconds() == null ? 0 : action.delaySeconds();
        if (delay < 0 || delay > 86400) throw new BusinessException("延时须在 0 到 86400 秒之间");
        row.put("delaySeconds", delay);
        row.put("templateId", null);
        row.put("recipient", null);
        row.put("contentVars", null);
        row.put("deviceId", null);
        row.put("commandPayload", null);
        row.put("alarmLevel", null);
        row.put("content", null);
        switch (type) {
            case "NOTIFY_SMS", "NOTIFY_EMAIL" -> {
                row.put("templateId", requireTemplate(action.templateId(), "NOTIFY_SMS".equals(type) ? 1 : 2));
                String recipient = required(action.recipient(), "收件人", 200);
                boolean isPhone = recipient.matches("1[3-9]\\d{9}");
                boolean isEmail = recipient.matches("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
                if ("NOTIFY_SMS".equals(type) && !isPhone) throw new BusinessException("短信收件人须为 11 位手机号");
                if ("NOTIFY_EMAIL".equals(type) && !isEmail) throw new BusinessException("邮件收件人须为邮箱地址");
                row.put("recipient", recipient);
                row.put("contentVars", serializeVars(action.contentVars()));
            }
            case "NOTIFY_WS" -> row.put("content", required(action.content(), "推送内容", 500));
            case "CREATE_ALARM" -> {
                int level = action.alarmLevel() == null ? 0 : action.alarmLevel();
                if (level < 1 || level > 3) throw new BusinessException("告警等级无效，须为 1 提示、2 一般、3 重要");
                row.put("alarmLevel", level);
                row.put("content", required(action.content(), "告警内容", 500));
            }
            case "DEVICE_DOWNLINK" -> {
                row.put("deviceId", requireDevice(action.deviceId()));
                row.put("commandPayload", required(action.commandPayload(), "下行命令内容", 1000));
            }
            default -> throw new BusinessException("动作类型无效：" + type);
        }
        int sort = action.sort() == null ? 0 : action.sort();
        if (sort < 0 || sort > 999) throw new BusinessException("动作顺序须在 0 到 999 之间");
        row.put("sort", sort);
        return row;
    }

    private long requireDevice(Long deviceId) {
        if (deviceId == null) throw new BusinessException("请选择设备");
        if (deviceMapper.selectCodeById(deviceId) == null) throw new BusinessException("设备不存在或已删除");
        return deviceId;
    }

    private long requireThingModel(Long thingModelId) {
        if (thingModelId == null) throw new BusinessException("请选择物模型");
        if (thingModelMapper.selectRootId(thingModelId) == null) throw new BusinessException("物模型不存在或不是顶级模型");
        return thingModelId;
    }

    private long requireTemplate(Long templateId, int expectedType) {
        if (templateId == null) throw new BusinessException("请选择消息模板");
        Map<String, Object> template = notifyTemplateMapper.selectById(templateId);
        if (template == null) throw new BusinessException("消息模板不存在或已删除");
        if (((Number) template.get("status")).intValue() != 1) throw new BusinessException("消息模板已停用：" + template.get("name"));
        if (((Number) template.get("type")).intValue() != expectedType) throw new BusinessException("消息模板类型与动作不匹配");
        return templateId;
    }

    private String serializeVars(Map<String, String> vars) {
        if (vars == null || vars.isEmpty()) return null;
        try {
            String serialized = json.writeValueAsString(vars);
            if (serialized.length() > 1000) throw new BusinessException("模板参数值不能超过 1000 个字符");
            return serialized;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("模板参数值序列化失败");
        }
    }

    private Integer normalizeDuration(Integer seconds) {
        if (seconds == null || seconds == 0) return null;
        if (seconds < 0 || seconds > 86400) throw new BusinessException("时长须在 0 到 86400 秒之间");
        return seconds;
    }

    private String required(String value, String label, int max) {
        String trimmed = optional(value, label, max);
        if (trimmed == null) throw new BusinessException(label + "不能为空");
        return trimmed;
    }

    private String optional(String value, String label, int max) {
        if (value == null || value.trim().isEmpty()) return null;
        String trimmed = value.trim();
        if (trimmed.length() > max) throw new BusinessException(label + "不能超过" + max + "个字符");
        return trimmed;
    }

    private String operator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : String.valueOf(authentication.getPrincipal());
    }
}
