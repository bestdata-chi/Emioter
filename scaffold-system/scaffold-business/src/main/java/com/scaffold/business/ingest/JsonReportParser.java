package com.scaffold.business.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.scaffold.business.ingest.InboundMetadataCache.DeviceInfo;
import com.scaffold.business.ingest.InboundMetadataCache.MeasurementField;
import com.scaffold.business.thingmodel.service.MeasurementPrecision;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import com.scaffold.business.thingmodel.service.ThingModelFormula.Formula;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JsonReportParser {
    private static final Logger log = LoggerFactory.getLogger(JsonReportParser.class);
    private final ObjectMapper json;
    private final ThingModelFormula formulas;

    public JsonReportParser(ObjectMapper json, ThingModelFormula formulas) {
        this.json = json;
        this.formulas = formulas;
    }

    public String deviceCode(JsonNode payload) {
        JsonNode value = payload == null ? null : payload.get("deviceCode");
        if (payload == null || !payload.isObject() || value == null || !value.isTextual() || value.asText().isBlank())
            throw new IllegalArgumentException("JSON report requires a non-empty deviceCode");
        return value.asText();
    }

    public ObjectNode measurements(JsonNode payload, DeviceInfo device) {
        String code = deviceCode(payload);
        if (!code.equals(device.deviceCode())) throw new IllegalArgumentException("deviceCode does not match device metadata");
        ObjectNode result = json.createObjectNode().put("deviceCode", code);
        Map<String, MeasurementField> fieldsByKey = new LinkedHashMap<>();
        for (MeasurementField field : device.fields()) fieldsByKey.put(String.join(".", field.path()), field);
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        for (MeasurementField field : device.fields()) {
            if ("calculated".equals(field.sourceType())) continue;
            JsonNode value = "fixed".equals(field.sourceType())
                    ? field.fixedValue() == null ? null : DecimalNode.valueOf(field.fixedValue())
                    : read(payload, field.path());
            if (value == null || value.isMissingNode() || value.isNull()) continue;
            JsonNode number = number(value);
            if (number == null) {
                // 单个字段不合法只跳过该字段，不能整包丢弃，否则同报文里其它测点也写不进时序库
                log.warn("Skip non-numeric measurement '{}' of device '{}': {}", String.join(".", field.path()), code, brief(value));
                continue;
            }
            // 按物模型步长取整后再进链路：入库、场景、转发、日志共用同一份数值
            BigDecimal rounded = MeasurementPrecision.round(number.decimalValue(), field.stepValue());
            put(result, field.path(), DecimalNode.valueOf(rounded));
            values.put(String.join(".", field.path()), rounded);
        }
        for (MeasurementField field : device.fields()) {
            if (!"calculated".equals(field.sourceType())) continue;
            try {
                Formula formula = formulas.parse(field.formula());
                Map<String, BigDecimal> inputs = new LinkedHashMap<>();
                for (String dependency : formula.dependencies()) {
                    MeasurementField source = fieldsByKey.get(dependency);
                    BigDecimal value = values.get(dependency);
                    if (source == null || value == null) {
                        log.warn("Skip calculated measurement '{}' of device '{}': dependency '{}' is missing",
                                String.join(".", field.path()), code, dependency);
                        inputs = null;
                        break;
                    }
                    inputs.put(dependency, value);
                }
                if (inputs == null) continue;
                BigDecimal calculated = MeasurementPrecision.round(formulas.evaluate(formula, inputs), field.stepValue());
                put(result, field.path(), DecimalNode.valueOf(calculated));
                values.put(String.join(".", field.path()), calculated);
            } catch (RuntimeException ex) {
                log.warn("Skip calculated measurement '{}' of device '{}': {}",
                        String.join(".", field.path()), code, ex.getMessage());
            }
        }
        return result;
    }

    /** 采集端常把数值包成字符串（如 "2.25"），数字与可解析的字符串都接受；其它类型返回 null。 */
    private JsonNode number(JsonNode value) {
        if (value.isNumber()) return value;
        if (!value.isTextual()) return null;
        String text = value.asText().trim();
        if (text.isEmpty()) return null;
        try {
            return DecimalNode.valueOf(new BigDecimal(text));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String brief(JsonNode value) {
        String text = value.isValueNode() ? value.asText() : value.toString();
        return text.length() > 40 ? text.substring(0, 40) + "…" : text;
    }

    public Map<String, Object> measurementMap(ObjectNode parsed) {
        deviceCode(parsed);
        Map<String, Object> result = new LinkedHashMap<>();
        parsed.fields().forEachRemaining(entry -> {
            if (!"deviceCode".equals(entry.getKey())) {
                collect(entry.getKey(), entry.getValue(), result);
            }
        });
        return result;
    }

    private void collect(String code, JsonNode value, Map<String, Object> result) {
        if (value instanceof ObjectNode object) {
            object.fields().forEachRemaining(entry -> collect(code + "_" + entry.getKey(), entry.getValue(), result));
        } else if (value.isNumber()) {
            result.put(code, value.decimalValue());
        } else {
            throw new IllegalArgumentException("Non-numeric measurement: " + code);
        }
    }

    private JsonNode read(JsonNode payload, List<String> path) {
        JsonNode current = payload;
        for (String segment : path) {
            current = current.path(segment);
            if (current.isMissingNode()) return current;
        }
        return current;
    }

    private void put(ObjectNode result, List<String> path, JsonNode value) {
        ObjectNode parent = result;
        for (int i = 0; i < path.size() - 1; i++) {
            String segment = path.get(i);
            JsonNode child = parent.get(segment);
            if (child == null) parent = parent.putObject(segment);
            else if (child instanceof ObjectNode object) parent = object;
            else throw new IllegalArgumentException("Conflicting measurement path: " + String.join(".", path));
        }
        parent.set(path.get(path.size() - 1), value.deepCopy());
    }
}
