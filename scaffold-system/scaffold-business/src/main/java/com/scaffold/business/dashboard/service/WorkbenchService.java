package com.scaffold.business.dashboard.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.device.service.DeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作台监测读数聚合。测值来自时序库，Redis 只缓存短 TTL 的聚合快照，不持久化测值。
 */
@Service
public class WorkbenchService {
    private static final Logger log = LoggerFactory.getLogger(WorkbenchService.class);
    private static final String CACHE_KEY = "scaffold:workbench:measurements";
    private static final Duration TTL = Duration.ofSeconds(15);
    private static final int MAX_ROWS = 50;
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() { };

    private final DeviceMapper devices;
    private final DeviceThingModelMapper fields;
    private final DeviceService deviceService;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public WorkbenchService(DeviceMapper devices, DeviceThingModelMapper fields, DeviceService deviceService,
            StringRedisTemplate redis, ObjectMapper json) {
        this.devices = devices;
        this.fields = fields;
        this.deviceService = deviceService;
        this.redis = redis;
        this.json = json;
    }

    public Map<String, Object> measurements() {
        Map<String, Object> cached = read();
        if (cached != null) return cached;
        Map<String, Object> data = load();
        write(data);
        return data;
    }

    private Map<String, Object> load() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> device : devices.selectPage(null, null, null, null, 0, MAX_ROWS)) {
            if (rows.size() >= MAX_ROWS) break;
            Long deviceId = ((Number) device.get("id")).longValue();
            Map<String, Map<String, Object>> latest = latest(deviceId);
            List<Map<String, Object>> nodes = fields.selectWorkbenchFields(deviceId);
            Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
            for (Map<String, Object> node : nodes) byId.put(((Number) node.get("id")).longValue(), node);
            for (Map<String, Object> node : nodes) {
                if (!"number".equals(node.get("dataType"))) continue;
                String code = flatCode(node, byId);
                Map<String, Object> value = latest.get(code);
                Map<String, Object> field = new LinkedHashMap<>();
                field.put("code", code);
                field.put("name", node.get("name"));
                field.put("unit", node.get("unit") == null ? "" : node.get("unit"));
                field.put("sourceType", node.get("sourceType"));
                field.put("value", value == null ? null : value.get("value"));
                field.put("time", value == null ? null : value.get("time"));
                field.put("minValue", node.get("minValue"));
                field.put("maxValue", node.get("maxValue"));
                field.put("state", state(value == null ? null : value.get("value"),
                        (BigDecimal) node.get("minValue"), (BigDecimal) node.get("maxValue")));
                rows.add(deviceRow(device, field));
                if (rows.size() >= MAX_ROWS) break;
            }
        }
        // 有实时测值的测点优先展示，未上报的排后面，避免工作台首屏全是空行
        rows.sort((a, b) -> {
            Object av = ((Map<?, ?>) a.get("field")).get("value");
            Object bv = ((Map<?, ?>) b.get("field")).get("value");
            return (av == null ? 1 : 0) - (bv == null ? 1 : 0);
        });
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rows", rows);
        data.put("cachedAt", System.currentTimeMillis());
        return data;
    }

    private Map<String, Object> deviceRow(Map<String, Object> device, Map<String, Object> field) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("deviceId", device.get("id"));
        row.put("deviceCode", device.get("deviceCode"));
        row.put("deviceName", device.get("deviceName"));
        row.put("category", device.get("category"));
        row.put("location", device.get("location"));
        row.put("groupName", device.get("groupName"));
        row.put("communicationStatus", device.get("communicationStatus"));
        row.put("deviceStatus", device.get("status"));
        row.put("field", field);
        return row;
    }

    /** 时序库不可用时只让该设备的读数为空，设备与物模型清单照常返回。 */
    private Map<String, Map<String, Object>> latest(Long deviceId) {
        try {
            return deviceService.getThingModelNowData(deviceId);
        } catch (Exception ex) {
            log.warn("工作台读取设备 {} 实时测值失败: {}", deviceId, ex.toString());
            return Map.of();
        }
    }

    /** 父链编码用下划线拼接，与入库时序库的测点编码保持一致。 */
    private String flatCode(Map<String, Object> node, Map<Long, Map<String, Object>> byId) {
        List<String> codes = new ArrayList<>();
        Map<String, Object> current = node;
        while (current != null && codes.size() <= 8) {
            codes.add(0, (String) current.get("code"));
            Object parent = current.get("parentId");
            current = parent == null || ((Number) parent).longValue() == 0
                    ? null : byId.get(((Number) parent).longValue());
        }
        return String.join("_", codes);
    }

    /** 量程内正常，接近上下限 10% 预警，超量程报警；无测值时为未连接。 */
    public static String state(Object rawValue, BigDecimal min, BigDecimal max) {
        if (rawValue == null) return "off";
        BigDecimal value;
        try {
            value = new BigDecimal(rawValue.toString());
        } catch (NumberFormatException ex) {
            return "off";
        }
        if (max != null && value.compareTo(max) > 0) return "bad";
        if (min != null && value.compareTo(min) < 0) return "bad";
        BigDecimal minEdge = min == null ? null : min.add(edge(min, max));
        BigDecimal maxEdge = max == null ? null : max.subtract(edge(min, max));
        if ((minEdge != null && value.compareTo(minEdge) <= 0)
                || (maxEdge != null && value.compareTo(maxEdge) >= 0)) return "warn";
        return "ok";
    }

    private static BigDecimal edge(BigDecimal min, BigDecimal max) {
        BigDecimal span = min != null && max != null ? max.subtract(min).abs()
                : min != null ? min.abs() : max.abs();
        return span.multiply(new BigDecimal("0.1"));
    }

    private Map<String, Object> read() {
        try {
            String cached = redis.opsForValue().get(CACHE_KEY);
            if (cached == null) return null;
            return json.readValue(cached, MAP_TYPE);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("工作台聚合缓存读取失败: {}", ex.toString());
            return null;
        }
    }

    private void write(Map<String, Object> data) {
        try {
            redis.opsForValue().set(CACHE_KEY, json.writeValueAsString(data), TTL);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("工作台聚合缓存写入失败: {}", ex.toString());
        }
    }
}
