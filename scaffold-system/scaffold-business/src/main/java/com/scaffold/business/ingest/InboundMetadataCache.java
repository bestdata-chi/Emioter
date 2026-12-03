package com.scaffold.business.ingest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.network.service.NetworkChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Service
public class InboundMetadataCache {
    private static final Logger log = LoggerFactory.getLogger(InboundMetadataCache.class);
    private static final Duration TTL = Duration.ofSeconds(3600);
    private static final String EMPTY = "null";
    private final NetworkMapper networks;
    private final DeviceMapper devices;
    private final DeviceThingModelMapper models;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public InboundMetadataCache(NetworkMapper networks, DeviceMapper devices, DeviceThingModelMapper models,
            StringRedisTemplate redis, ObjectMapper json) {
        this.networks = networks;
        this.devices = devices;
        this.models = models;
        this.redis = redis;
        this.json = json;
    }

    public NetworkInfo findNetwork(String type, int port) {
        return lookup(networkKey(type, port), NetworkInfo.class, () -> {
            Map<String, Object> row = networks.selectEnabledByPort(type, port);
            return row == null ? null : new NetworkInfo(((Number) row.get("id")).longValue(),
                    (String) row.get("name"), (String) row.get("type"),
                    ((Number) row.get("listenPort")).intValue(), (String) row.get("protocol"));
        });
    }

    public DeviceInfo findDevice(String code) {
        return lookup(deviceKey(code), DeviceInfo.class, () -> {
            Map<String, Object> row = devices.selectInboundByCode(code);
            if (row == null) return null;
            long id = ((Number) row.get("id")).longValue();
            Object networkId = row.get("networkId");
            return new DeviceInfo(id, (String) row.get("deviceCode"),
                    networkId == null ? null : ((Number) networkId).longValue(),
                    ((Number) row.get("status")).intValue(), fields(models.selectInboundFields(id)));
        });
    }

    public List<DeviceInfo> findDevicesByNetwork(long networkId) {
        return devices.selectInboundByNetwork(networkId).stream().map(row -> {
            long id = ((Number) row.get("id")).longValue();
            return new DeviceInfo(id, (String) row.get("deviceCode"), networkId,
                    ((Number) row.get("status")).intValue(), fields(models.selectInboundFields(id)));
        }).toList();
    }

    public void evictNetwork(String type, Integer port) {
        if (port != null && ("tcp".equals(type) || "udp".equals(type))) evict(networkKey(type, port));
    }

    public void evictDevice(String code) {
        if (code != null && !code.isBlank()) evict(deviceKey(code));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNetworkChange(NetworkChanged change) {
        evictNetwork(change.oldType(), change.oldPort());
        evictNetwork(change.newType(), change.newPort());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeviceChange(DeviceMetadataChanged change) {
        change.codes().forEach(this::evictDevice);
    }

    private List<MeasurementField> fields(List<Map<String, Object>> rows) {
        Map<Long, Map<String, Object>> byId = new HashMap<>();
        for (Map<String, Object> row : rows) byId.put(((Number) row.get("id")).longValue(), row);
        List<MeasurementField> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (!"number".equals(row.get("dataType"))) continue;
            List<String> path = new ArrayList<>();
            long parent = ((Number) row.get("id")).longValue();
            while (parent != 0) {
                Map<String, Object> node = byId.get(parent);
                if (node == null || path.size() >= 8) throw new IllegalStateException("Invalid thing model hierarchy");
                path.add(0, (String) node.get("code"));
                parent = ((Number) node.get("parentId")).longValue();
            }
            result.add(new MeasurementField(List.copyOf(path), (String) row.get("sourceType"),
                    (BigDecimal) row.get("fixedValue"), (String) row.get("formula"), (BigDecimal) row.get("stepValue")));
        }
        return List.copyOf(result);
    }

    private <T> T lookup(String key, Class<T> type, Supplier<T> loader) {
        try {
            String cached = redis.opsForValue().get(key);
            if (EMPTY.equals(cached)) return null;
            if (cached != null) return json.readValue(cached, type);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Inbound metadata cache read failed for {}: {}", key, ex.toString());
        }
        T value = loader.get();
        try {
            redis.opsForValue().set(key, value == null ? EMPTY : json.writeValueAsString(value), TTL);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Inbound metadata cache write failed for {}: {}", key, ex.toString());
        }
        return value;
    }

    private void evict(String key) {
        try {
            redis.delete(key);
        } catch (DataAccessException ex) {
            log.warn("Inbound metadata cache eviction failed for {}: {}", key, ex.toString());
        }
    }

    private String networkKey(String type, int port) { return "scaffold:ingest:network:" + type + ':' + port; }
    private String deviceKey(String code) { return "scaffold:ingest:device:" + code; }

    public record NetworkInfo(long id, String name, String type, int port, String protocol) { }
    public record DeviceInfo(long id, String deviceCode, Long networkId, int status, List<MeasurementField> fields) { }
    /**
     * 未配置步长时 stepValue 为 null：旧版本缓存的 JSON 里没有该字段，反序列化后同样是 null，
     * 此时按默认 2 位处理，避免升级瞬间的存量缓存报错。
     */
    public record MeasurementField(List<String> path, String sourceType, BigDecimal fixedValue, String formula,
            BigDecimal stepValue) {
        public MeasurementField(List<String> path, String sourceType, BigDecimal fixedValue, String formula) {
            this(path, sourceType, fixedValue, formula, null);
        }
    }
}
