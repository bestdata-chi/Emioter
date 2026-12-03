package com.scaffold.business.ingest;

import com.bestdata.em.tsoss.api.DataPoint;
import com.bestdata.em.tsoss.api.TimeSeriesClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.scaffold.business.ingest.InboundMetadataCache.DeviceInfo;
import com.scaffold.business.ingest.InboundMetadataCache.NetworkInfo;
import com.scaffold.business.forward.engine.ForwardEngine;
import com.scaffold.business.forward.engine.ForwardPayloadFilter;
import com.scaffold.business.scene.engine.SceneRuleEngine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.List;

@Service
public class InboundMessageService {
    private static final Logger log = LoggerFactory.getLogger(InboundMessageService.class);
    private final InboundMetadataCache cache;
    private final JsonReportParser parser;
    private final ObjectMapper json;
    private final TimeSeriesClient timeSeriesClient;
    private final SceneRuleEngine sceneEngine;
    private final ForwardEngine forwardEngine;
    private final ForwardPayloadFilter forwardFilter;

    public InboundMessageService(InboundMetadataCache cache, JsonReportParser parser, ObjectMapper json,
            TimeSeriesClient timeSeriesClient, SceneRuleEngine sceneEngine, ForwardEngine forwardEngine,
            ForwardPayloadFilter forwardFilter) {
        this.cache = cache;
        this.parser = parser;
        this.json = json;
        this.timeSeriesClient = timeSeriesClient;
        this.sceneEngine = sceneEngine;
        this.forwardEngine = forwardEngine;
        this.forwardFilter = forwardFilter;
    }

    public Long process(String type, int port, byte[] bytes) {
        try {
            NetworkInfo network = cache.findNetwork(type, port);
            if (network == null) {
                log.warn("No enabled network component for {} port {}", type, port);
                return null;
            }
            if ("SL651".equals(network.protocol())) {
                log.error("SL651 report received on {} port {} for network component '{}' (id={}); parser is not implemented",
                        type, port, network.name(), network.id());
                return null;
            }
            if (!"json_passthrough".equals(network.protocol())) {
                log.error("Unsupported protocol '{}' on {} port {} for network component id={}",
                        network.protocol(), type, port, network.id());
                return null;
            }
            JsonNode payload = json.readTree(bytes);
            String code = parser.deviceCode(payload);
            DeviceInfo device = cache.findDevice(code);
            if (device == null) {
                log.warn("Unknown deviceCode '{}' on {} port {}", code, type, port);
                return null;
            }
            if (device.status() != 1) {
                return Objects.equals(device.networkId(), network.id()) ? device.id() : null;
            }
            if (!Objects.equals(device.networkId(), network.id())) {
                log.warn("Device '{}' has network component mismatch on {} port {}", code, type, port);
                return null;
            }
            // 只把物模型里配置过的属性转发出去；deviceCode 由过滤器统一保留
            forwardEngine.onMessage(device.id(), code, forwardFilter.filter(payload,
                    device.fields().stream().map(field -> field.path()).toList()));
            ObjectNode parsed = parser.measurements(payload, device);
            Map<String, Object> measurements = parser.measurementMap(parsed);
            if (measurements.isEmpty()) {
                log.warn("Report for device '{}' (id={}) via {} port {} has no usable numeric measurement",
                        code, device.id(), type, port);
                return device.id();
            }
            ArrayList<DataPoint> list = new ArrayList<>();
            for (Map.Entry<String, Object> measurement : measurements.entrySet()) {
                // 精度已在解析阶段按物模型步长取整，这里不再二次 setScale，避免覆盖各测点的步长精度
                DataPoint p = new DataPoint(measurement.getKey(), String.valueOf(device.id()), System.currentTimeMillis(),
                        new BigDecimal(measurement.getValue().toString()).floatValue());
                list.add(p);
            }
            timeSeriesClient.batchWrite(list);
            sceneEngine.onMeasurements(device.id(), measurements);
            log.info("Parsed JSON report for device '{}' (id={}) via {} port {} network component id={}: {}",
                    code, device.id(), type, port, network.id(), json.writeValueAsString(measurements));
            return device.id();
        } catch (IOException | IllegalArgumentException ex) {
            log.warn("Rejected {} report on port {}: {}", type, port, ex.getMessage());
        } catch (RuntimeException ex) {
            log.error("Failed to process {} report on port {}", type, port, ex);
        }
        return null;
    }

    public Long identifyDevice(String type, int port, byte[] bytes) {
        try {
            NetworkInfo network = cache.findNetwork(type, port);
            if (network == null) return null;
            for (DeviceInfo device : cache.findDevicesByNetwork(network.id())) {
                if (contains(bytes, device.deviceCode())) return device.id();
            }
        } catch (RuntimeException ex) {
            log.debug("Could not identify device on {} port {}: {}", type, port, ex.toString());
        }
        return null;
    }

    private boolean contains(byte[] bytes, String code) {
        byte[] expected = code.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        for (int start = 0; start <= bytes.length - expected.length; start++) {
            int i = 0;
            while (i < expected.length && bytes[start + i] == expected[i]) i++;
            if (i == expected.length) return true;
        }
        return false;
    }
}
