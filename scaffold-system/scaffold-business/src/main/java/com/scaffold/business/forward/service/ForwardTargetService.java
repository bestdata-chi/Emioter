package com.scaffold.business.forward.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.forward.domain.dto.ForwardTargetWriteRequest;
import com.scaffold.business.forward.engine.ForwardFlow;
import com.scaffold.business.forward.engine.ForwardSender;
import com.scaffold.business.forward.mapper.ForwardMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.scaffold.system.domain.vo.IdResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ForwardTargetService {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final ForwardMapper mapper;
    private final ForwardRuleService rules;
    private final ForwardSender sender;
    private final ObjectMapper json;

    public ForwardTargetService(ForwardMapper mapper, ForwardRuleService rules, ForwardSender sender, ObjectMapper json) {
        this.mapper = mapper;
        this.rules = rules;
        this.sender = sender;
        this.json = json;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, String protocol, Integer status) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectTargetPage(keyword, protocol, status, (pageNum - 1) * pageSize, pageSize),
                mapper.countTargets(keyword, protocol, status), pageNum, pageSize);
    }

    public String export(String keyword, String protocol, Integer status) {
        List<List<Object>> rows = mapper.selectTargetPage(keyword, protocol, status, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("name"), row.get("organization"), row.get("contactPerson"),
                        row.get("contactPhone"), String.valueOf(row.get("protocol")).toUpperCase(), address(row),
                        ((Number) row.get("status")).intValue() == 1 ? "启用" : "停用",
                        row.get("remark") == null ? "" : row.get("remark"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("目标名称", "单位名称", "负责人", "联系方式", "转发方式", "目标地址", "状态", "备注", "创建时间"), rows);
    }

    @Transactional
    public IdResponse create(ForwardTargetWriteRequest request) {
        Map<String, Object> row = validated(request);
        mapper.insertTarget(row, operator());
        return new IdResponse(((Number) row.get("id")).longValue());
    }

    @Transactional
    public void update(Long id, ForwardTargetWriteRequest request) {
        if (mapper.selectTargetById(id) == null) throw new BusinessException("转发目标不存在或已删除");
        if (mapper.updateTarget(id, validated(request), operator()) == 0) throw new BusinessException("转发目标不存在或已删除");
        rules.touchTarget(id);
    }

    @Transactional
    public void delete(Long id) {
        if (mapper.selectTargetById(id) == null) throw new BusinessException("转发目标不存在或已删除");
        rules.bindTarget(id, List.of());
        if (mapper.softDeleteTarget(id, operator()) == 0) throw new BusinessException("转发目标不存在或已删除");
    }

    /**
     * 用一个真实连接向目标发送可识别报文，便于现场核对「发送端认为成功、接收端却没数据」的问题。
     * 报文与业务转发同样是不带换行的裸 JSON，只是多一个 probe 标记。
     */
    public Map<String, Object> probe(Long id) {
        Map<String, Object> row = mapper.selectTargetById(id);
        if (row == null) throw new BusinessException("转发目标不存在或已删除");
        String protocol = String.valueOf(row.get("protocol"));
        Object portValue = row.get("port");
        Integer port = portValue instanceof Number number ? number.intValue() : null;
        ForwardFlow.Target target = new ForwardFlow.Target(id, String.valueOf(row.get("name")), protocol,
                row.get("ip") == null ? null : String.valueOf(row.get("ip")), port,
                row.get("apiUrl") == null ? null : String.valueOf(row.get("apiUrl")),
                row.get("suffix") == null ? null : String.valueOf(row.get("suffix")));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("probe", true);
        body.put("targetId", id);
        body.put("targetName", target.name());
        body.put("at", LocalDateTime.now().format(STAMP));
        String payload;
        try {
            payload = json.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new BusinessException("测试报文序列化失败");
        }
        byte[] bytes = ForwardFlow.withSuffix(payload.getBytes(StandardCharsets.UTF_8), target.suffix());
        long started = System.nanoTime();
        String error = null;
        try {
            sender.send(target, bytes);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            error = "发送线程被中断";
        } catch (Exception ex) {
            error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        }
        long duration = (System.nanoTime() - started) / 1_000_000;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", error == null);
        result.put("protocol", protocol);
        result.put("address", ForwardSender.address(target));
        result.put("bytes", bytes.length);
        result.put("durationMs", duration);
        result.put("suffix", target.suffix() == null ? "" : target.suffix());
        result.put("payload", payload);
        result.put("message", error == null ? "已向 " + ForwardSender.address(target) + " 发送测试报文"
                : "发送失败：" + error);
        return result;
    }

    private Map<String, Object> validated(ForwardTargetWriteRequest request) {
        if (request == null) throw new BusinessException("转发目标信息不能为空");
        String protocol = required(request.protocol(), "转发方式", 8).toLowerCase();
        if (!List.of("tcp", "udp", "http").contains(protocol)) throw new BusinessException("转发方式仅支持 TCP、UDP、HTTP");
        int status = request.status() == null ? 1 : request.status();
        if (status != 0 && status != 1) throw new BusinessException("目标状态无效");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", required(request.name(), "目标名称", 100));
        row.put("organization", required(request.organization(), "单位名称", 200));
        row.put("contactPerson", required(request.contactPerson(), "负责人", 64));
        String phone = required(request.contactPhone(), "联系方式", 32);
        if (!phone.matches("[0-9+()\\- ]{5,32}")) throw new BusinessException("联系方式格式无效");
        row.put("contactPhone", phone);
        row.put("protocol", protocol);
        row.put("status", status);
        row.put("remark", optional(request.remark(), "备注", 500));
        row.put("config", config(protocol, request));
        return row;
    }

    private String config(String protocol, ForwardTargetWriteRequest request) {
        try {
            if ("http".equals(protocol)) {
                String apiUrl = required(request.apiUrl(), "API 地址", 1000);
                URI uri;
                try {
                    uri = URI.create(apiUrl);
                } catch (IllegalArgumentException ex) {
                    throw new BusinessException("API 地址格式无效");
                }
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if (!List.of("http", "https").contains(scheme) || uri.getHost() == null) {
                    throw new BusinessException("API 地址须为完整的 HTTP/HTTPS 地址");
                }
                return json.writeValueAsString(Map.of("apiUrl", apiUrl));
            }
            String ip = required(request.ip(), "IP 地址", 100);
            validateIp(ip);
            int port = request.port() == null ? 0 : request.port();
            if (port < 1 || port > 65535) throw new BusinessException("端口须为 1 至 65535");
            Map<String, Object> config = new LinkedHashMap<>();
            config.put("ip", ip);
            config.put("port", port);
            String suffix = suffixOf(request.suffix());
            if (!suffix.isEmpty()) config.put("suffix", suffix);
            return json.writeValueAsString(config);
        } catch (JsonProcessingException ex) {
            throw new BusinessException("转发配置序列化失败");
        }
    }

    /** 报文结尾符：空表示原样发送；lf / crlf 供按行解析的接收方使用。 */
    private String suffixOf(String value) {
        String suffix = value == null ? "" : value.trim().toLowerCase();
        if (suffix.isEmpty() || "none".equals(suffix)) return "";
        if (!List.of("lf", "crlf").contains(suffix)) {
            throw new BusinessException("报文结尾仅支持不追加、换行（LF）或回车换行（CRLF）");
        }
        return suffix;
    }

    private void validateIp(String ip) {
        if (ip.matches("[0-9.]+")) {
            String[] parts = ip.split("\\.", -1);
            if (parts.length != 4) throw new BusinessException("IPv4 地址格式无效");
            for (String part : parts) {
                if (part.isEmpty() || part.length() > 3) throw new BusinessException("IPv4 地址格式无效");
                try {
                    if (Integer.parseInt(part) > 255) throw new BusinessException("IPv4 地址格式无效");
                } catch (NumberFormatException ex) {
                    throw new BusinessException("IPv4 地址格式无效");
                }
            }
            return;
        }
        if (!ip.contains(":") || ip.contains("%")) throw new BusinessException("IP 地址格式无效");
        try {
            if (!(InetAddress.getByName(ip) instanceof Inet6Address)) throw new BusinessException("IPv6 地址格式无效");
        } catch (UnknownHostException ex) {
            throw new BusinessException("IPv6 地址格式无效");
        }
    }

    private String address(Map<String, Object> row) {
        return "http".equals(row.get("protocol")) ? String.valueOf(row.get("apiUrl"))
                : row.get("ip") + ":" + row.get("port");
    }

    private String required(String value, String label, int max) {
        String trimmed = optional(value, label, max);
        if (trimmed == null) throw new BusinessException(label + "不能为空");
        return trimmed;
    }

    private String optional(String value, String label, int max) {
        if (value == null || value.trim().isEmpty()) return null;
        String trimmed = value.trim();
        if (trimmed.length() > max) throw new BusinessException(label + "不能超过" + max + "个字符");
        return trimmed;
    }

    private String operator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : String.valueOf(authentication.getPrincipal());
    }
}
