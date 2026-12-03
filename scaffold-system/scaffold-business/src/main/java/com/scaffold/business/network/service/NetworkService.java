package com.scaffold.business.network.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.scaffold.business.network.domain.dto.NetworkWriteRequest;
import com.scaffold.business.network.domain.dto.NetworkCredentialResponse;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

@Service
public class NetworkService {
    private static final String ALPHANUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final NetworkMapper mapper;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final byte[] credentialKey;

    public NetworkService(NetworkMapper mapper, ObjectMapper objectMapper, ApplicationEventPublisher eventPublisher,
            Environment environment) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        String applicationSecret = environment.getProperty("scaffold.jwt.secret",
                "scaffold-network-credential-key-development-only");
        this.credentialKey = deriveCredentialKey(applicationSecret);
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, String type, Integer status) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectPage(keyword, type, status, (pageNum - 1) * pageSize, pageSize),
                mapper.count(keyword, type, status), pageNum, pageSize);
    }

    public List<Map<String, Object>> options() { return mapper.selectOptions(); }

    public PageResult<Map<String, Object>> connections(Long networkId, PageQuery query, String ip, Integer connected) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectConnectionPage(networkId, ip, connected, (pageNum - 1) * pageSize, pageSize),
                mapper.countConnections(networkId, ip, connected), pageNum, pageSize);
    }

    public String export(String keyword, String type, Integer status) {
        List<List<Object>> rows = mapper.selectPage(keyword, type, status, 0, 5000).stream()
                .map(row -> List.of(row.get("name"), row.get("type"), protocolLabel(row.get("protocol")), row.get("listenPort") == null ? "客户端" : row.get("listenPort"),
                        ((Number) row.get("status")).intValue() == 1 ? "启用" : "停用",
                        row.get("remark") == null ? "" : row.get("remark"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("组件名称", "传输类型", "协议", "监听端口", "状态", "备注", "创建时间"), rows);
    }

    @Transactional
    public NetworkCredentialResponse create(NetworkWriteRequest request) {
        Map<String, Object> row = validate(request, null, null);
        if (mapper.countName((String) row.get("name"), null) > 0) throw new BusinessException("网络组件名称已存在");
        NetworkCredentialResponse credential = null;
        if ("mqtt".equals(row.get("type"))) {
            ObjectNode config = (ObjectNode) row.get("config");
            credential = createMqttCredential(config);
            config.put("password", encrypt(credential.password()));
            row.put("salt", config.remove("passwordSalt").asText());
            row.put("config", json(config));
            row.put("mqttUsername", credential.username());
        }
        if (row.get("config") instanceof JsonNode config) row.put("config", json(config));
        mapper.insert(row, operator());
        eventPublisher.publishEvent(changed(((Number) row.get("id")).longValue(), null, row));
        if (credential != null) {
            mapper.insertMqttUser(credential.username(), hash(credential.password(), (String) row.get("salt")), (String) row.get("salt"));
            return new NetworkCredentialResponse(((Number) row.get("id")).longValue(), credential.username(), credential.password(), credential.clientId());
        }
        return new NetworkCredentialResponse(((Number) row.get("id")).longValue(), null, null, null);
    }

    @Transactional
    public NetworkCredentialResponse update(Long id, NetworkWriteRequest request) {
        Map<String, Object> old = id == null ? null : mapper.selectById(id);
        if (old == null) throw new BusinessException("网络组件不存在");
        Map<String, Object> row = validate(request, id, old);
        if (mapper.countName((String) row.get("name"), id) > 0) throw new BusinessException("网络组件名称已存在");
        String oldUsername = (String) old.get("mqttUsername");
        String type = (String) row.get("type");
        NetworkCredentialResponse credential = null;
        if ("mqtt".equals(type) && oldUsername == null) {
            ObjectNode config = (ObjectNode) row.get("config");
            credential = createMqttCredential(config);
            config.put("password", encrypt(credential.password()));
            row.put("salt", config.remove("passwordSalt").asText());
            row.put("config", json(config));
            row.put("mqttUsername", credential.username());
        } else if ("mqtt".equals(type)) {
            ObjectNode config = (ObjectNode) row.get("config");
            config.put("username", oldUsername);
            JsonNode oldConfig = parseConfig(old.get("config"));
            if (oldConfig.hasNonNull("password")) config.set("password", oldConfig.get("password"));
            row.put("config", json(config));
            row.put("mqttUsername", oldUsername);
            row.put("salt", old.get("mqttSalt"));
        }
        if (row.get("config") instanceof JsonNode config) row.put("config", json(config));
        if (mapper.update(id, row, operator()) == 0) throw new BusinessException("网络组件不存在");
        eventPublisher.publishEvent(changed(id, old, row));
        if (credential != null) {
            mapper.insertMqttUser(credential.username(), hash(credential.password(), (String) row.get("salt")), (String) row.get("salt"));
            return new NetworkCredentialResponse(id, credential.username(), credential.password(), credential.clientId());
        }
        if (oldUsername != null && !"mqtt".equals(type)) mapper.deleteMqttUser(oldUsername);
        return new NetworkCredentialResponse(id, null, null, null);
    }

    @Transactional
    public void delete(Long id) {
        if (mapper.countDevices(id) > 0) throw new BusinessException("该网络组件仍被设备使用，不能删除");
        Map<String, Object> network = mapper.selectById(id);
        if (network != null && network.get("mqttUsername") != null) mapper.deleteMqttUser((String) network.get("mqttUsername"));
        if (mapper.delete(id) == 0) throw new BusinessException("网络组件不存在");
        eventPublisher.publishEvent(changed(id, network, null));
    }

    private NetworkChanged changed(Long id, Map<String, Object> old, Map<String, Object> current) {
        return new NetworkChanged(id, old == null ? null : (String) old.get("type"),
                old == null || old.get("listenPort") == null ? null : ((Number) old.get("listenPort")).intValue(),
                current == null ? null : (String) current.get("type"),
                current == null || current.get("listenPort") == null ? null : ((Number) current.get("listenPort")).intValue());
    }

    private Map<String, Object> validate(NetworkWriteRequest request, Long excludeId, Map<String, Object> old) {
        if (request == null) throw new BusinessException("网络组件信息不能为空");
        String name = required(request.name(), "网络组件名称", 100);
        String type = request.type();
        if (type == null || !List.of("tcp", "udp", "mqtt").contains(type)) throw new BusinessException("网络传输类型无效");
        if (!List.of("json_passthrough", "SL651").contains(request.protocol()))
            throw new BusinessException("网络协议无效");
        if (request.config() == null || !request.config().isObject()) throw new BusinessException("网络配置必须为 JSON 对象");
        int status = request.status() == null ? 1 : request.status();
        if (status != 0 && status != 1) throw new BusinessException("网络组件状态无效");
        Integer port = null;
        if ("tcp".equals(type) || "udp".equals(type)) {
            JsonNode portNode = request.config().get("port");
            if (portNode == null || !portNode.canConvertToInt()) throw new BusinessException("请填写监听端口");
            port = portNode.intValue();
            if (port < 1 || port > 65535) throw new BusinessException("端口范围须为 1 至 65535");
            if (mapper.countPort(type, port, excludeId) > 0) throw new BusinessException("该网络类型的监听端口已被网络组件配置");
            if (status == 1 && (old == null || !Integer.valueOf(1).equals(old.get("status")) || !type.equals(old.get("type"))
                    || old.get("listenPort") == null || port.intValue() != ((Number) old.get("listenPort")).intValue()))
                ensurePortAvailable(type, port);
            if ("tcp".equals(type)) validateTcp(request.config());
            if ("udp".equals(type)) validateUdp(request.config());
        } else {
            JsonNode brokerPort = request.config().get("brokerPort");
            if (brokerPort == null || !brokerPort.canConvertToInt() || brokerPort.intValue() < 1 || brokerPort.intValue() > 65535)
                throw new BusinessException("请填写有效的 MQTT 服务端口");
            required(text(request.config(), "brokerHost"), "MQTT 服务地址", 255);
            required(text(request.config(), "clientId"), "MQTT Client ID", 128);
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("type", type);
        row.put("protocol", request.protocol());
        row.put("config", request.config().deepCopy());
        row.put("listenPort", port);
        row.put("mqttUsername", null);
        row.put("salt", null);
        row.put("status", status);
        row.put("remark", optional(request.remark(), "备注", 500));
        return row;
    }

    private NetworkCredentialResponse createMqttCredential(ObjectNode config) {
        String username;
        do { username = random(ALPHANUM, 8); } while (mapper.countMqttUsername(username) > 0);
        String password = random(ALPHANUM, 24);
        String salt = random(LETTERS, 6);
        config.put("username", username);
        config.put("passwordSalt", salt);
        return new NetworkCredentialResponse(0L, username, password, text(config, "clientId"));
    }

    private String hash(String password, String salt) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest((password + salt).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private byte[] deriveCredentialKey(String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update("scaffold-network-mqtt-password-v1".getBytes(StandardCharsets.UTF_8));
            return digest.digest(secret.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private String encrypt(String value) {
        try {
            byte[] nonce = new byte[12];
            RANDOM.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(credentialKey, "AES"), new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[nonce.length + encrypted.length];
            System.arraycopy(nonce, 0, combined, 0, nonce.length);
            System.arraycopy(encrypted, 0, combined, nonce.length, encrypted.length);
            return "enc:v1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new BusinessException("MQTT 凭据加密失败");
        }
    }

    private JsonNode parseConfig(Object config) {
        try {
            return config instanceof JsonNode node ? node : objectMapper.readTree(String.valueOf(config));
        } catch (JsonProcessingException ex) {
            throw new BusinessException("网络组件配置 JSON 无效");
        }
    }

    private String random(String alphabet, int length) {
        StringBuilder value = new StringBuilder(length);
        for (int i = 0; i < length; i++) value.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        return value.toString();
    }

    private void validateTcp(JsonNode config) {
        JsonNode framing = config.get("framing");
        String mode = framing == null ? "none" : text(framing, "mode");
        if (mode == null || !List.of("none", "delimiter", "fixed_length", "length_field").contains(mode)) throw new BusinessException("TCP 拆包方式无效");
        if ("delimiter".equals(mode)) required(text(framing, "delimiter"), "拆包分隔符", 32);
        if ("fixed_length".equals(mode)) checkPositive(framing, "frameLength", "固定包长");
        if ("length_field".equals(mode)) {
            JsonNode offset = framing.get("lengthFieldOffset");
            if (offset == null || !offset.canConvertToInt() || offset.intValue() < 0 || offset.intValue() > 65535)
                throw new BusinessException("长度字段偏移须为 0 至 65535 的整数");
            JsonNode length = framing.get("lengthFieldLength");
            if (length == null || !length.canConvertToInt() || length.intValue() < 1 || length.intValue() > 4)
                throw new BusinessException("长度字段长度须为 1 至 4 字节");
        }
    }

    private void validateUdp(JsonNode config) {
        JsonNode max = config.get("maxDatagramBytes");
        if (max != null && (!max.canConvertToInt() || max.intValue() < 1 || max.intValue() > 65507))
            throw new BusinessException("UDP 数据报上限须为 1 至 65507 字节");
    }

    private void checkPositive(JsonNode node, String field, String label) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.canConvertToInt() || value.intValue() < 1 || value.intValue() > 65535)
            throw new BusinessException(label + "须为 1 至 65535 的整数");
    }

    private void ensurePortAvailable(String type, int port) {
        try {
            if ("tcp".equals(type)) {
                try (ServerSocket socket = new ServerSocket()) { socket.setReuseAddress(false); socket.bind(new InetSocketAddress(port)); }
            } else {
                try (DatagramSocket socket = new DatagramSocket(null)) { socket.setReuseAddress(false); socket.bind(new InetSocketAddress(port)); }
            }
        } catch (IOException ex) {
            throw new BusinessException(type.toUpperCase() + " 端口 " + port + " 已被占用或当前进程无权监听");
        }
    }

    private String json(JsonNode node) {
        try { return objectMapper.writeValueAsString(node); }
        catch (JsonProcessingException ex) { throw new BusinessException("网络配置 JSON 无效"); }
    }

    private String text(JsonNode node, String field) { return node == null || node.get(field) == null ? null : node.get(field).asText(); }
    private String protocolLabel(Object protocol) {
        return switch (String.valueOf(protocol)) {
            case "json_passthrough" -> "JSON透传";
            case "SL651" -> "SL651水文协议";
            default -> String.valueOf(protocol);
        };
    }
    private String required(String value, String label, int max) {
        String result = optional(value, label, max);
        if (result == null) throw new BusinessException(label + "不能为空");
        return result;
    }
    private String optional(String value, String label, int max) {
        if (value == null || value.trim().isEmpty()) return null;
        String result = value.trim();
        if (result.length() > max) throw new BusinessException(label + "不能超过" + max + "个字符");
        return result;
    }
    private String operator() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? "system" : String.valueOf(auth.getPrincipal());
    }
}
