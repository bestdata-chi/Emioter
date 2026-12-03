package com.scaffold.business.scene.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.ingest.DeviceStatusWebSocket;
import com.scaffold.business.notify.mapper.NotifyTemplateMapper;
import com.scaffold.business.notify.service.NotifyService;
import com.scaffold.business.scene.mapper.SceneMapper;
import com.scaffold.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 单个场景动作的执行器：告警、站内推送、短信、邮件；设备下行留待阶段 6。 */
@Component
public class SceneActionExecutor {
    private static final Logger log = LoggerFactory.getLogger(SceneActionExecutor.class);

    public static final String OK = "OK";
    public static final String SKIPPED = "SKIPPED";
    public static final String FAIL = "FAIL";

    private final SceneMapper scenes;
    private final NotifyTemplateMapper templates;
    private final NotifyService notify;
    private final DeviceStatusWebSocket statusWebSocket;
    private final ObjectMapper json;

    public SceneActionExecutor(SceneMapper scenes, NotifyTemplateMapper templates, NotifyService notify,
            DeviceStatusWebSocket statusWebSocket, ObjectMapper json) {
        this.scenes = scenes;
        this.templates = templates;
        this.notify = notify;
        this.statusWebSocket = statusWebSocket;
        this.json = json;
    }

    public record Result(String status, String message) {
        public static Result ok(String message) {
            return new Result(OK, message);
        }

        public static Result skipped(String message) {
            return new Result(SKIPPED, message);
        }

        public static Result fail(String message) {
            return new Result(FAIL, message);
        }

        public boolean failed() {
            return FAIL.equals(status);
        }
    }

    /** 执行一个动作；vars 为运行时变量（场景、设备、测值），动作里配置的固定参数优先。 */
    public Result execute(SceneFlow.Action action, SceneFlow.LoadedScene scene, Map<String, String> vars,
            Long deviceId, Long thingModelId) {
        Map<String, String> merged = merge(configVars(action), vars);
        try {
            return switch (action.type()) {
                case "CREATE_ALARM" -> alarm(action, scene, merged, deviceId, thingModelId);
                case "NOTIFY_WS" -> push(action, scene, merged);
                case "NOTIFY_SMS", "NOTIFY_EMAIL" -> send(action, scene, merged);
                case "DEVICE_DOWNLINK" -> Result.skipped("设备下行通道尚未开放（阶段 6），命令未发送");
                default -> Result.fail("未知动作类型：" + action.type());
            };
        } catch (BusinessException ex) {
            return Result.fail(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Scene action {} failed: {}", action.id(), ex.toString());
            return Result.fail(ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private Result alarm(SceneFlow.Action action, SceneFlow.LoadedScene scene, Map<String, String> vars,
            Long deviceId, Long thingModelId) {
        String content = notify.render(requireContent(action), vars);
        int level = action.alarmLevel() == null ? 2 : action.alarmLevel();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sceneId", scene.id());
        row.put("deviceId", deviceId);
        row.put("thingModelId", thingModelId);
        row.put("alarmLevel", level);
        row.put("content", truncate(content, 500));
        row.put("createBy", "scene");
        scenes.insertAlarm(row);
        Object id = row.get("id");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("kind", "ALARM");
        payload.put("alarmId", id);
        payload.put("sceneId", scene.id());
        payload.put("sceneName", scene.name());
        payload.put("alarmLevel", level);
        payload.put("content", content);
        payload.put("time", vars.get("time"));
        statusWebSocket.broadcastScene(payload);
        return Result.ok("告警记录已生成" + (id == null ? "" : "（#" + id + "）"));
    }

    private Result push(SceneFlow.Action action, SceneFlow.LoadedScene scene, Map<String, String> vars) {
        String content = notify.render(requireContent(action), vars);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("kind", "NOTIFY");
        payload.put("sceneId", scene.id());
        payload.put("sceneName", scene.name());
        payload.put("content", content);
        payload.put("time", vars.get("time"));
        statusWebSocket.broadcastScene(payload);
        return Result.ok("站内推送已发出");
    }

    private Result send(SceneFlow.Action action, SceneFlow.LoadedScene scene, Map<String, String> vars) {
        if (action.templateId() == null) return Result.fail("未配置消息模板");
        Map<String, Object> template = templates.selectById(action.templateId());
        if (template == null) return Result.fail("消息模板不存在或已删除");
        if (((Number) template.get("status")).intValue() != 1) return Result.fail("消息模板已停用：" + template.get("name"));
        String platform = (String) template.get("platform");
        int expected = "NOTIFY_SMS".equals(action.type()) ? 1 : 2;
        if (((Number) template.get("type")).intValue() != expected) return Result.fail("消息模板类型与动作不匹配");
        String recipient = action.recipient();
        if (recipient == null || recipient.isBlank()) return Result.fail("未配置收件人");
        NotifyService.SendResult result = expected == 1
                ? notify.sendSms(platform, action.templateId(), recipient.trim(), vars)
                : notify.sendMail(platform, action.templateId(), recipient.trim(), vars);
        return result.ok()
                ? Result.ok(expected == 1 ? "短信已发送" : "邮件已发送")
                : Result.fail("发送失败：" + result.message());
    }

    private String requireContent(SceneFlow.Action action) {
        String content = action.content();
        if (content == null || content.isBlank()) throw new BusinessException("动作未配置文件内容");
        return content;
    }

    private Map<String, String> configVars(SceneFlow.Action action) {
        String text = action.contentVars();
        if (text == null || text.isBlank()) return Map.of();
        try {
            Map<String, String> vars = new LinkedHashMap<>();
            json.readTree(text).fields().forEachRemaining(entry -> vars.put(entry.getKey(), entry.getValue().asText("")));
            return vars;
        } catch (Exception ex) {
            log.warn("Action {} content vars unreadable: {}", action.id(), ex.toString());
            return Map.of();
        }
    }

    /** 运行时变量在前，动作配置的固定值覆盖同名键。 */
    private Map<String, String> merge(Map<String, String> configured, Map<String, String> runtime) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (runtime != null) merged.putAll(runtime);
        merged.putAll(configured);
        return merged;
    }

    private String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
