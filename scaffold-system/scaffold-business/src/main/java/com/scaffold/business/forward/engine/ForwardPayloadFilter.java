package com.scaffold.business.forward.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 按设备物模型裁剪上报报文：只转发物模型里配置过的属性 code。
 * <p>
 * 例：报文为 {"deviceCode":"D1","a":1,"b":2,"c":3}，物模型只建模了 a，则转发 {"deviceCode":"D1","a":1}。
 * deviceCode 是设备标识而非属性，任何时候都保留，否则接收方无法判断数据来源。
 * 设备没有绑定物模型（allowedPaths 为空）时不做裁剪，保持原有「原样转发」行为，避免把未建模设备的上报掐断。
 */
@Component
public class ForwardPayloadFilter {
    private static final String DEVICE_CODE = "deviceCode";

    public JsonNode filter(JsonNode payload, Collection<List<String>> allowedPaths) {
        if (payload == null || !payload.isObject()) return payload;
        Set<String> allowed = flatten(allowedPaths);
        if (allowed.isEmpty()) return payload;
        ObjectNode result = JsonNodeFactory.instance.objectNode();
        copy((ObjectNode) payload, result, "", allowed);
        return result;
    }

    private Set<String> flatten(Collection<List<String>> allowedPaths) {
        Set<String> allowed = new HashSet<>();
        if (allowedPaths == null) return allowed;
        for (List<String> path : allowedPaths) {
            if (path == null || path.isEmpty()) continue;
            allowed.add(String.join(".", path));
        }
        return allowed;
    }

    /**
     * @param prefix 当前节点在物模型中的路径，根节点为空串
     */
    private void copy(ObjectNode source, ObjectNode target, String prefix, Set<String> allowed) {
        source.fields().forEachRemaining(entry -> {
            String key = entry.getKey();
            String full = prefix.isEmpty() ? key : prefix + "." + key;
            JsonNode value = entry.getValue();
            if (prefix.isEmpty() && DEVICE_CODE.equals(key)) {
                target.set(key, value);
                return;
            }
            if (allowed.contains(full)) {
                target.set(key, value);
                return;
            }
            if (!hasDeeper(full, allowed) || !value.isObject()) return;
            ObjectNode sub = target.putObject(key);
            copy((ObjectNode) value, sub, full, allowed);
            // 整棵子树都没有建模字段时不要留下空对象，否则会转发 "TEMP":{}
            if (sub.isEmpty()) target.remove(key);
        });
    }

    private boolean hasDeeper(String prefix, Set<String> allowed) {
        String head = prefix + ".";
        for (String path : allowed) {
            if (path.length() > head.length() && path.startsWith(head)) return true;
        }
        return false;
    }
}
