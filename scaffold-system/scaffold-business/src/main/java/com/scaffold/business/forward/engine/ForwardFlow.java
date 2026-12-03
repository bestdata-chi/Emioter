package com.scaffold.business.forward.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 转发路由快照及 JSON 数组转换。 */
public final class ForwardFlow {
    private ForwardFlow() { }

    public record Rule(String id, String name, String code, List<Target> targets) { }
    /** suffix：报文结尾符，空表示原样发送，lf / crlf 用于需要按行解析的接收方。 */
    public record Target(long id, String name, String protocol, String ip, Integer port, String apiUrl, String suffix) { }

    /** 把结尾符拼到报文体后；suffix 为空时直接返回原数组，避免无谓拷贝。 */
    public static byte[] withSuffix(byte[] body, String suffix) {
        byte[] tail = switch (suffix == null ? "" : suffix.trim().toLowerCase()) {
            case "lf" -> new byte[] { '\n' };
            case "crlf" -> new byte[] { '\r', '\n' };
            default -> new byte[0];
        };
        if (tail.length == 0) return body;
        byte[] all = new byte[body.length + tail.length];
        System.arraycopy(body, 0, all, 0, body.length);
        System.arraycopy(tail, 0, all, body.length, tail.length);
        return all;
    }

    public static List<Long> ids(ObjectMapper json, Object value) {
        if (value == null) return List.of();
        if (value instanceof List<?> list) return list.stream().map(ForwardFlow::asLong).filter(Objects::nonNull).toList();
        try {
            List<Long> parsed = json.readValue(String.valueOf(value), new TypeReference<>() { });
            return parsed == null ? List.of() : parsed.stream().filter(Objects::nonNull).toList();
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("转发关系 JSON 无效", ex);
        }
    }

    /** JSON 列经驱动可能以字符串返回（如 config->>'$.port'），统一按 Number / 字符串数字解析。 */
    public static Long asLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.longValue();
        String text = String.valueOf(value).trim();
        if (text.isEmpty() || "null".equalsIgnoreCase(text)) return null;
        try {
            return new BigDecimal(text).longValue();
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static String idJson(ObjectMapper json, List<Long> ids) {
        try {
            return json.writeValueAsString(ids == null ? List.of() : ids);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("转发关系序列化失败", ex);
        }
    }

    public static List<Rule> plans(ObjectMapper json, List<Map<String, Object>> rules,
            List<Map<String, Object>> targets) {
        Map<Long, Target> enabledTargets = new java.util.HashMap<>();
        for (Map<String, Object> row : targets) {
            Long id = asLong(row.get("id"));
            if (id == null) continue;
            Long port = asLong(row.get("port"));
            Target target = new Target(id, (String) row.get("name"), (String) row.get("protocol"),
                    (String) row.get("ip"), port == null ? null : port.intValue(), (String) row.get("apiUrl"),
                    (String) row.get("suffix"));
            enabledTargets.put(target.id(), target);
        }
        return rules.stream().map(row -> new Rule((String) row.get("id"), (String) row.get("name"),
                (String) row.get("code"), ids(json, row.get("targetIds")).stream()
                        .map(enabledTargets::get).filter(Objects::nonNull).toList())).toList();
    }
}
