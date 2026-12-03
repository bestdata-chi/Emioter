package com.scaffold.business.notify.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.notify.domain.dto.NotifyTemplateWriteRequest;
import com.scaffold.business.notify.mapper.NotifyTemplateMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.scaffold.system.domain.vo.IdResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class NotifyTemplateService {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");
    private static final Pattern PARAM_KEY = Pattern.compile("[A-Za-z0-9_]{1,64}");
    private static final Set<String> SMS_PLATFORMS = Set.of("aliyun", "tencent");
    private static final Set<String> MAIL_PLATFORMS = Set.of("mail_163", "mail_qq");

    private final NotifyTemplateMapper mapper;
    private final ObjectMapper json;

    public NotifyTemplateService(NotifyTemplateMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, Integer type, String platform, Integer status) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        long total = mapper.count(keyword, type, platform, status);
        return PageResult.of(mapper.selectPage(keyword, type, platform, status, (pageNum - 1) * pageSize, pageSize),
                total, pageNum, pageSize);
    }

    public String export(String keyword, Integer type, String platform, Integer status) {
        List<List<Object>> rows = mapper.selectPage(keyword, type, platform, status, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("name"), typeLabel(row.get("type")), platformLabel((String) row.get("platform")),
                        row.get("templateId"), row.get("signName"), row.get("subject"), row.get("content"),
                        row.get("params"), ((Number) row.get("status")).intValue() == 1 ? "启用" : "停用",
                        row.get("remark"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("模板名称", "模板类型", "发送平台", "平台模板 ID", "短信签名", "邮件主题", "模板内容", "参数说明", "状态", "备注", "创建时间"), rows);
    }

    public static String typeLabel(Object type) {
        return type instanceof Number n && n.intValue() == 2 ? "邮件" : "短信";
    }

    public static String platformLabel(String platform) {
        return switch (platform) {
            case "aliyun" -> "阿里云短信";
            case "tencent" -> "腾讯云短信";
            case "mail_163" -> "网易163邮箱";
            case "mail_qq" -> "QQ邮箱";
            default -> platform;
        };
    }

    public IdResponse create(NotifyTemplateWriteRequest request) {
        Map<String, Object> row = validated(request);
        mapper.insert(row, operator());
        return new IdResponse(((Number) row.get("id")).longValue());
    }

    public void update(Long id, NotifyTemplateWriteRequest request) {
        Map<String, Object> row = validated(request);
        if (mapper.update(id, row, operator()) == 0) throw new BusinessException("模板不存在或已删除");
    }

    public void delete(Long id) {
        if (mapper.softDelete(id, operator()) == 0) throw new BusinessException("模板不存在或已删除");
    }

    private Map<String, Object> validated(NotifyTemplateWriteRequest request) {
        if (request == null) throw new BusinessException("模板信息不能为空");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", required(request.name(), "模板名称", 100));
        int type = request.type() == null ? 0 : request.type();
        if (type != 1 && type != 2) throw new BusinessException("模板类型无效");
        row.put("type", type);
        String platform = required(request.platform(), "发送平台", 32);
        Set<String> allowed = type == 1 ? SMS_PLATFORMS : MAIL_PLATFORMS;
        if (!allowed.contains(platform)) throw new BusinessException("发送平台与模板类型不匹配");
        row.put("platform", platform);
        if (type == 1) {
            row.put("templateId", required(request.templateId(), "平台模板 ID", 100));
            row.put("signName", required(request.signName(), "短信签名", 100));
            row.put("subject", null);
        } else {
            row.put("templateId", null);
            row.put("signName", null);
            row.put("subject", required(request.subject(), "邮件主题", 200));
        }
        String content = required(request.content(), "模板内容", 2000);
        row.put("content", content);
        row.put("params", validateParams(request.params(), content));
        if (request.status() != null && request.status() != 0 && request.status() != 1) throw new BusinessException("状态无效");
        row.put("status", request.status() == null ? 1 : request.status());
        row.put("remark", optional(request.remark(), "备注", 500));
        return row;
    }

    /** 校验参数说明 JSON：数组元素须含合法且唯一的 key；模板内容中引用的占位符必须已声明。 */
    private String validateParams(String params, String content) {
        if (params == null || params.trim().isEmpty()) {
            Matcher matcher = PLACEHOLDER.matcher(content);
            if (matcher.find()) throw new BusinessException("模板内容使用了占位符 " + matcher.group() + "，请补充参数说明");
            return null;
        }
        JsonNode nodes;
        try {
            nodes = json.readTree(params);
        } catch (Exception ex) {
            throw new BusinessException("参数说明不是合法的 JSON");
        }
        if (!nodes.isArray() || nodes.isEmpty()) throw new BusinessException("参数说明须为非空 JSON 数组");
        Set<String> keys = new HashSet<>();
        List<Map<String, Object>> cleaned = new ArrayList<>();
        for (JsonNode node : nodes) {
            if (!node.isObject()) throw new BusinessException("参数说明数组元素须为对象");
            String key = node.path("key").asText("").trim();
            if (!PARAM_KEY.matcher(key).matches()) throw new BusinessException("参数键须为 1-64 位字母、数字或下划线：" + key);
            if (!keys.add(key)) throw new BusinessException("参数键重复：" + key);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", key);
            item.put("label", node.path("label").asText("").trim());
            item.put("example", node.path("example").asText("").trim());
            cleaned.add(item);
        }
        Matcher matcher = PLACEHOLDER.matcher(content);
        List<String> missing = new ArrayList<>();
        while (matcher.find()) if (!keys.contains(matcher.group(1))) missing.add(matcher.group());
        if (!missing.isEmpty()) throw new BusinessException("模板内容使用了未声明的占位符：" + String.join("、", missing));
        String serialized;
        try {
            serialized = json.writeValueAsString(cleaned);
        } catch (Exception ex) {
            throw new BusinessException("参数说明序列化失败");
        }
        if (serialized.length() > 1000) throw new BusinessException("参数说明不能超过 1000 个字符");
        return serialized;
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
