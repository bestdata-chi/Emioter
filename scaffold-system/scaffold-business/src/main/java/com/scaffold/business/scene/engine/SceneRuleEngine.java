package com.scaffold.business.scene.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.scene.mapper.SceneMapper;
import com.scaffold.business.thingmodel.mapper.ThingModelMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 场景触发引擎。
 * <p>事件来源三条：设备上线（{@code DeviceConnectionTracker.deviceReported}）、设备离线（TCP 断连）、
 * 物模型测值上报（{@code InboundMessageService}）；另由 {@link SceneScheduler} 每秒驱动定时条件与延时队列。
 * <p>规则常驻内存，场景增删改提交后按 {@link SceneChanged} 事件失效重建，收包线程只做投递、不参与评估。
 */
@Service
public class SceneRuleEngine {
    private static final Logger log = LoggerFactory.getLogger(SceneRuleEngine.class);
    private static final String SILENT_KEY = "scaffold:scene:silent:";
    private static final DateTimeFormatter HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int SNAPSHOT_LIMIT = 2000;

    private final SceneMapper scenes;
    private final DeviceMapper devices;
    private final ThingModelMapper models;
    private final SceneActionExecutor actions;
    private final SceneDelayQueue delays;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    private final ExecutorService worker;
    private final Map<Long, SceneFlow.LoadedScene> cache = new ConcurrentHashMap<>();
    private final Map<Long, String> modelCodes = new ConcurrentHashMap<>();
    private final Map<Long, String> modelNames = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, BigDecimal>> lastValues = new ConcurrentHashMap<>();
    private final Map<Long, Long> timerNextFire = new ConcurrentHashMap<>();
    private volatile boolean loaded;

    public SceneRuleEngine(SceneMapper scenes, DeviceMapper devices, ThingModelMapper models,
            SceneActionExecutor actions, SceneDelayQueue delays, StringRedisTemplate redis, ObjectMapper json) {
        this.scenes = scenes;
        this.devices = devices;
        this.models = models;
        this.actions = actions;
        this.delays = delays;
        this.redis = redis;
        this.json = json;
        this.worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(5000),
                runnable -> {
                    Thread thread = new Thread(runnable, "scene-engine");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.DiscardOldestPolicy());
        delays.setRunner(this::runDelayed);
    }

    // ── 事件入口（收包/连接线程调用，只投递） ──────────────────────

    public void onDeviceOnline(Long deviceId) {
        if (deviceId == null) return;
        submit(() -> dispatchDeviceEvent(deviceId, "DEVICE_ONLINE"));
    }

    public void onDevicesOffline(Collection<Long> deviceIds) {
        if (deviceIds == null || deviceIds.isEmpty()) return;
        List<Long> ids = List.copyOf(deviceIds);
        submit(() -> ids.forEach(id -> dispatchDeviceEvent(id, "DEVICE_OFFLINE")));
    }

    public void onMeasurements(long deviceId, Map<String, Object> measurements) {
        Map<String, BigDecimal> values = decimals(measurements);
        if (values.isEmpty()) return;
        submit(() -> dispatchMeasurementEvent(deviceId, values));
    }

    private void submit(Runnable task) {
        try {
            worker.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException ex) {
                    log.error("Scene rule evaluation failed", ex);
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Scene engine queue rejected event: {}", ex.toString());
        }
    }

    // ── 事件评估 ────────────────────────────────────────────────

    private void dispatchDeviceEvent(long deviceId, String type) {
        for (SceneFlow.LoadedScene scene : enabledScenes()) {
            if (!inWindow(scene)) continue;
            List<SceneFlow.Condition> hits = scene.conditions().stream()
                    .filter(condition -> type.equals(condition.type())
                            && condition.deviceId() != null && condition.deviceId() == deviceId)
                    .toList();
            if (hits.isEmpty()) continue;
            if ("all".equals(scene.triggerMode()) && !allSatisfied(scene)) continue;
            fire(scene, type, hits, vars(scene, deviceId, null, null), deviceId, null);
        }
    }

    private void dispatchMeasurementEvent(long deviceId, Map<String, BigDecimal> values) {
        lastValues.put(deviceId, values);
        for (SceneFlow.LoadedScene scene : enabledScenes()) {
            if (!inWindow(scene)) continue;
            List<SceneFlow.Condition> hits = new ArrayList<>();
            SceneFlow.Condition matched = null;
            BigDecimal matchedValue = null;
            for (SceneFlow.Condition condition : scene.conditions()) {
                if (condition.deviceId() == null || condition.deviceId() != deviceId) continue;
                if (!"PROPERTY_REPORT".equals(condition.type()) && !"PROPERTY_VALUE".equals(condition.type())) continue;
                BigDecimal value = valueOf(values, modelCode(condition.thingModelId()));
                if (value == null) continue;
                if ("PROPERTY_VALUE".equals(condition.type()) && !match(condition, value)) continue;
                hits.add(condition);
                if (matched == null) {
                    matched = condition;
                    matchedValue = value;
                }
            }
            if (hits.isEmpty()) continue;
            if ("all".equals(scene.triggerMode()) && !allSatisfied(scene)) continue;
            fire(scene, "PROPERTY_REPORT", hits, vars(scene, deviceId, matched.thingModelId(), matchedValue),
                    deviceId, matched.thingModelId());
        }
    }

    /** 全部条件模式：除定时条件外，逐条用「当前状态」复核。定时条件只在定时触发路径成立。 */
    private boolean allSatisfied(SceneFlow.LoadedScene scene) {
        for (SceneFlow.Condition condition : scene.conditions()) {
            switch (condition.type()) {
                case "DEVICE_ONLINE" -> {
                    Integer status = devices.selectCommunicationStatus(condition.deviceId());
                    if (status == null || status != 1) return false;
                }
                case "DEVICE_OFFLINE" -> {
                    Integer status = devices.selectCommunicationStatus(condition.deviceId());
                    if (status == null || status != 2) return false;
                }
                case "PROPERTY_REPORT" -> {
                    if (lastValue(condition) == null) return false;
                }
                case "PROPERTY_VALUE" -> {
                    BigDecimal value = lastValue(condition);
                    if (value == null || !match(condition, value)) return false;
                }
                default -> {
                    return false;
                }
            }
        }
        return true;
    }

    // ── 定时条件 ────────────────────────────────────────────────

    /** 由调度器每秒调用：cron 到期则触发，并重新计算下次触发时刻。 */
    public void tickTimers() {
        long now = System.currentTimeMillis();
        for (SceneFlow.LoadedScene scene : enabledScenes()) {
            if (!inWindow(scene)) continue;
            for (SceneFlow.Condition condition : scene.conditions()) {
                if (!"TIMER".equals(condition.type()) || condition.cron() == null) continue;
                Long due = timerNextFire.get(condition.id());
                if (due == null) {
                    timerNextFire.put(condition.id(), nextFire(condition.cron()));
                    continue;
                }
                if (due > now) continue;
                timerNextFire.put(condition.id(), nextFire(condition.cron()));
                if ("all".equals(scene.triggerMode()) && !allSatisfied(scene)) continue;
                fire(scene, "TIMER", List.of(condition), vars(scene, null, null, null), null, null);
            }
        }
    }

    private long nextFire(String cron) {
        try {
            LocalDateTime next = CronExpression.parse(cron).next(LocalDateTime.now());
            if (next == null) return Long.MAX_VALUE;
            return next.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (IllegalArgumentException ex) {
            log.warn("Invalid scene cron '{}': {}", cron, ex.getMessage());
            return Long.MAX_VALUE;
        }
    }

    // ── 触发与动作执行 ──────────────────────────────────────────

    private void fire(SceneFlow.LoadedScene scene, String source, List<SceneFlow.Condition> hits,
            Map<String, String> vars, Long deviceId, Long thingModelId) {
        if (!acquireSilent(scene)) {
            log.debug("Scene {} skipped by silent window ({}s)", scene.id(), scene.silentSeconds());
            return;
        }
        List<Map<String, Object>> results = new ArrayList<>();
        boolean success = true;
        String error = null;
        for (SceneFlow.Action action : scene.actions()) {
            if (action.delaySeconds() > 0) {
                delays.schedule(scene.id(), action.id(), vars, action.delaySeconds(), source);
                results.add(result(action, SceneActionExecutor.SKIPPED,
                        "已排入延时队列，" + action.delaySeconds() + " 秒后执行"));
                continue;
            }
            SceneActionExecutor.Result result = actions.execute(action, scene, vars, deviceId, thingModelId);
            results.add(result(action, result.status(), result.message()));
            if (result.failed()) {
                success = false;
                if (error == null) error = action.type() + "：" + result.message();
            }
        }
        writeLog(scene.id(), source, hits, results, success, error);
        scenes.touchTriggered(scene.id());
    }

    /** 延时动作到期执行：动作与变量快照都从队列还原，单独写一条 DELAY 日志。 */
    private void runDelayed(SceneDelayQueue.Task task) {
        Map<String, Object> actionRow = scenes.selectAction(task.actionId());
        if (actionRow == null) {
            log.warn("Delayed scene action {} no longer exists", task.actionId());
            return;
        }
        SceneFlow.Action action = SceneFlow.Action.of(actionRow);
        Map<String, Object> sceneRow = scenes.selectById(task.sceneId());
        String name = sceneRow == null || sceneRow.get("name") == null ? "" : String.valueOf(sceneRow.get("name"));
        SceneFlow.LoadedScene scene = new SceneFlow.LoadedScene(task.sceneId(), name, "any", 0, null, null,
                List.of(), List.of());
        SceneActionExecutor.Result result = actions.execute(action, scene, task.vars(), action.deviceId(), null);
        writeLog(task.sceneId(), "DELAY", List.of(),
                List.of(result(action, result.status(), result.message())),
                !result.failed(), result.failed() ? result.message() : null);
    }

    private boolean acquireSilent(SceneFlow.LoadedScene scene) {
        int seconds = scene.silentSeconds();
        if (seconds <= 0) return true;
        try {
            return Boolean.TRUE.equals(redis.opsForValue()
                    .setIfAbsent(SILENT_KEY + scene.id(), String.valueOf(System.currentTimeMillis()),
                            Duration.ofSeconds(seconds)));
        } catch (DataAccessException ex) {
            // 静默期依赖 Redis，不可用时按「不静默」处理，避免漏触发
            log.warn("Scene silent window check failed: {}", ex.toString());
            return true;
        }
    }

    // ── 规则装配 ────────────────────────────────────────────────

    private Collection<SceneFlow.LoadedScene> enabledScenes() {
        if (!loaded) {
            synchronized (this) {
                if (!loaded) rebuild();
            }
        }
        return cache.values();
    }

    private void rebuild() {
        Map<Long, SceneFlow.LoadedScene> rebuilt = new LinkedHashMap<>();
        try {
            for (Map<String, Object> row : scenes.selectEnabled()) {
                long id = ((Number) row.get("id")).longValue();
                List<SceneFlow.Condition> conditions = scenes.selectConditions(id).stream()
                        .map(SceneFlow.Condition::of).toList();
                List<SceneFlow.Action> actions = scenes.selectActions(id).stream()
                        .map(SceneFlow.Action::of).toList();
                rebuilt.put(id, new SceneFlow.LoadedScene(id, (String) row.get("name"),
                        String.valueOf(row.getOrDefault("triggerMode", "any")),
                        row.get("silentSeconds") == null ? 0 : ((Number) row.get("silentSeconds")).intValue(),
                        time(row.get("effectiveStartTime")), time(row.get("effectiveEndTime")),
                        conditions, actions));
            }
        } catch (RuntimeException ex) {
            log.error("Scene rule cache rebuild failed", ex);
            return;
        }
        cache.clear();
        cache.putAll(rebuilt);
        loaded = true;
        log.info("Scene rule cache loaded: {} enabled scene(s)", rebuilt.size());
    }

    /** 场景增删改提交后失效规则缓存。 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSceneChanged(SceneChanged change) {
        invalidate();
    }

    public synchronized void invalidate() {
        loaded = false;
        cache.clear();
        modelCodes.clear();
        modelNames.clear();
        timerNextFire.clear();
    }

    @PreDestroy
    public void shutdown() {
        worker.shutdownNow();
    }

    // ── 工具方法 ────────────────────────────────────────────────

    private LocalTime time(Object value) {
        if (value == null) return null;
        String text = String.valueOf(value);
        return text.isBlank() ? null : LocalTime.parse(text, HOUR_MINUTE);
    }

    private boolean inWindow(SceneFlow.LoadedScene scene) {
        if (scene.start() == null || scene.end() == null) return true;
        LocalTime now = LocalTime.now();
        return !now.isBefore(scene.start()) && !now.isAfter(scene.end());
    }

    private String modelCode(Long thingModelId) {
        if (thingModelId == null) return "";
        return modelCodes.computeIfAbsent(thingModelId, id -> Objects.requireNonNullElse(models.selectCodeById(id), ""));
    }

    private String modelName(Long thingModelId) {
        if (thingModelId == null) return "";
        return modelNames.computeIfAbsent(thingModelId, id -> Objects.requireNonNullElse(models.selectNameById(id), ""));
    }

    /** 测值键是物模型编码路径（根模型或 根_子），根模型条件取精确命中或首个子节点测值。 */
    private BigDecimal valueOf(Map<String, BigDecimal> values, String code) {
        if (code == null || code.isEmpty()) return null;
        BigDecimal exact = values.get(code);
        if (exact != null) return exact;
        String prefix = code + "_";
        for (Map.Entry<String, BigDecimal> entry : values.entrySet()) {
            if (entry.getKey().startsWith(prefix)) return entry.getValue();
        }
        return null;
    }

    private BigDecimal lastValue(SceneFlow.Condition condition) {
        Map<String, BigDecimal> values = condition.deviceId() == null ? null : lastValues.get(condition.deviceId());
        return values == null ? null : valueOf(values, modelCode(condition.thingModelId()));
    }

    private boolean match(SceneFlow.Condition condition, BigDecimal value) {
        BigDecimal threshold = condition.threshold();
        if (threshold == null) return false;
        int compare = value.compareTo(threshold);
        return switch (condition.operator() == null ? "" : condition.operator()) {
            case "gt" -> compare > 0;
            case "gte" -> compare >= 0;
            case "lt" -> compare < 0;
            case "lte" -> compare <= 0;
            case "eq" -> compare == 0;
            case "ne" -> compare != 0;
            case "between" -> condition.threshold2() != null && compare >= 0 && value.compareTo(condition.threshold2()) <= 0;
            case "between_out" -> condition.threshold2() != null && (compare < 0 || value.compareTo(condition.threshold2()) > 0);
            default -> false;
        };
    }

    private Map<String, BigDecimal> decimals(Map<String, Object> measurements) {
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        if (measurements == null) return values;
        measurements.forEach((key, value) -> {
            if (key == null || value == null) return;
            try {
                values.put(key, value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString()));
            } catch (NumberFormatException ex) {
                log.debug("Skip non-numeric measurement {}={}", key, value);
            }
        });
        return values;
    }

    private Map<String, String> vars(SceneFlow.LoadedScene scene, Long deviceId, Long thingModelId, BigDecimal value) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("sceneName", scene.name());
        vars.put("time", LocalDateTime.now().format(TIMESTAMP));
        if (deviceId != null) {
            Map<String, Object> device = devices.selectBriefById(deviceId);
            if (device != null) {
                vars.put("deviceCode", Objects.toString(device.get("deviceCode"), ""));
                vars.put("deviceName", Objects.toString(device.get("deviceName"), ""));
            }
        }
        if (thingModelId != null) {
            vars.put("modelCode", modelCode(thingModelId));
            vars.put("modelName", modelName(thingModelId));
        }
        if (value != null) vars.put("value", value.stripTrailingZeros().toPlainString());
        return vars;
    }

    private Map<String, Object> result(SceneFlow.Action action, String status, String message) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("actionId", action.id());
        row.put("type", action.type());
        row.put("status", status);
        row.put("message", message);
        return row;
    }

    private void writeLog(long sceneId, String source, List<SceneFlow.Condition> hits,
            List<Map<String, Object>> results, boolean success, String error) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sceneId", sceneId);
        row.put("triggerSource", source);
        row.put("conditionSnapshot", snippet(hits.stream().map(this::snapshot).toList()));
        row.put("actionResults", snippet(results));
        row.put("success", success ? 1 : 0);
        row.put("errorMsg", error == null ? null : cut(error, 500));
        try {
            scenes.insertLog(row);
        } catch (RuntimeException ex) {
            log.warn("Scene log write failed: scene={} source={} error={}", sceneId, source, ex.toString());
        }
    }

    private Map<String, Object> snapshot(SceneFlow.Condition condition) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("type", condition.type());
        row.put("deviceId", condition.deviceId());
        row.put("thingModelId", condition.thingModelId());
        row.put("operator", condition.operator());
        row.put("threshold", condition.threshold());
        row.put("threshold2", condition.threshold2());
        return row;
    }

    private String snippet(Object value) {
        try {
            return cut(json.writeValueAsString(value), SNAPSHOT_LIMIT);
        } catch (Exception ex) {
            return null;
        }
    }

    private String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
