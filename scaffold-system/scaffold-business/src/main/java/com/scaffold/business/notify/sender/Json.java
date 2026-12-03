package com.scaffold.business.notify.sender;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

/** 短信发送器的 JSON 解析工具：ObjectMapper 线程安全，可静态复用。 */
final class Json {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Json() {
    }

    /** 解析为 Map，失败抛出 IllegalArgumentException。 */
    static Map<String, Object> readValue(String body) {
        try {
            return MAPPER.readValue(body, Map.class);
        } catch (Exception ex) {
            throw new IllegalArgumentException("响应不是合法 JSON：" + body, ex);
        }
    }

    static JsonNode readTree(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (Exception ex) {
            throw new IllegalArgumentException("响应不是合法 JSON：" + body, ex);
        }
    }
}
