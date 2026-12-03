package com.scaffold.business.forward.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.forward.domain.dto.ForwardRuleWriteRequest;
import com.scaffold.business.forward.engine.ForwardConfigChanged;
import com.scaffold.business.forward.engine.ForwardFlow;
import com.scaffold.business.forward.mapper.ForwardMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ForwardRuleService {
    private static final String ALPHANUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ForwardMapper mapper;
    private final DeviceMapper devices;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;

    public ForwardRuleService(ForwardMapper mapper, DeviceMapper devices, ObjectMapper json,
            ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.devices = devices;
        this.json = json;
        this.events = events;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, Integer enabled) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        List<Map<String, Object>> rows = mapper.selectRulePage(keyword, enabled,
                (pageNum - 1) * pageSize, pageSize).stream().map(this::normalizeRule).toList();
        return PageResult.of(rows, mapper.countRules(keyword, enabled), pageNum, pageSize);
    }

    public List<Map<String, Object>> options() {
        return mapper.selectRuleOptions().stream().map(this::normalizeRule).toList();
    }

    /** 星图一次读取规则与目标摘要，只要求转发列表查看权限。 */
    public Map<String, Object> graph() {
        return Map.of("rules", options(), "targets", mapper.selectTargetPage(null, null, null, 0, 5000));
    }

    public Map<String, Object> detail(String id) {
        return normalizeRule(requireRule(id));
    }

    public String export(String keyword, Integer enabled) {
        List<List<Object>> rows = mapper.selectRulePage(keyword, enabled, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("name"), row.get("code"),
                        ((Number) row.get("enabled")).intValue() == 1 ? "启用" : "停用",
                        row.get("deviceCount"), row.get("targetCount"), row.get("remark") == null ? "" : row.get("remark"),
                        row.get("lastForwardedAt") == null ? "从未转发" : row.get("lastForwardedAt"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("转发名称", "转发编码", "状态", "设备数", "目标数", "备注", "最近转发", "创建时间"), rows);
    }

    @Transactional
    public Map<String, String> create(ForwardRuleWriteRequest request) {
        Map<String, Object> row = validated(request);
        String id = UUID.randomUUID().toString();
        row.put("id", id);
        row.put("code", randomCode());
        mapper.insertRule(row, operator());
        publishDevices(ForwardFlow.ids(json, row.get("deviceIds")));
        return Map.of("id", id);
    }

    @Transactional
    public void update(String id, ForwardRuleWriteRequest request) {
        Map<String, Object> old = requireRule(id);
        Map<String, Object> row = validated(request);
        if (mapper.updateRule(id, row, operator()) == 0) throw new BusinessException("转发规则不存在或已删除");
        publishDevices(union(ForwardFlow.ids(json, old.get("deviceIds")), ForwardFlow.ids(json, row.get("deviceIds"))));
    }

    @Transactional
    public void configureDevices(String id, List<Long> deviceIds) {
        Map<String, Object> old = requireRule(id);
        List<Long> cleaned = requireDevices(deviceIds);
        if (mapper.updateRuleDevices(id, ForwardFlow.idJson(json, cleaned), operator()) == 0) {
            throw new BusinessException("转发规则不存在或已删除");
        }
        publishDevices(union(ForwardFlow.ids(json, old.get("deviceIds")), cleaned));
    }

    @Transactional
    public void toggle(String id, int enabled) {
        Map<String, Object> old = requireRule(id);
        if (mapper.updateRuleEnabled(id, enabled, operator()) == 0) throw new BusinessException("转发规则不存在或已删除");
        publishDevices(ForwardFlow.ids(json, old.get("deviceIds")));
    }

    @Transactional
    public void delete(String id) {
        Map<String, Object> old = requireRule(id);
        if (mapper.softDeleteRule(id, operator()) == 0) throw new BusinessException("转发规则不存在或已删除");
        publishDevices(ForwardFlow.ids(json, old.get("deviceIds")));
    }

    /** 新增目标后或编辑绑定关系时，以提交的规则集合为最终绑定结果。 */
    @Transactional
    public void bindTarget(Long targetId, List<String> ruleIds) {
        if (mapper.selectTargetById(targetId) == null) throw new BusinessException("转发目标不存在或已删除");
        Set<String> selected = cleanRuleIds(ruleIds);
        selected.forEach(this::requireRule);
        Set<String> affected = new LinkedHashSet<>(selected);
        mapper.selectRulesByTarget(targetId).forEach(rule -> affected.add((String) rule.get("id")));
        Set<Long> deviceIds = new LinkedHashSet<>();
        for (String ruleId : affected) {
            Map<String, Object> rule = requireRule(ruleId);
            List<Long> oldTargets = ForwardFlow.ids(json, rule.get("targetIds"));
            List<Long> nextTargets = selected.contains(ruleId)
                    ? union(oldTargets, List.of(targetId)) : oldTargets.stream().filter(id -> !id.equals(targetId)).toList();
            if (!oldTargets.equals(nextTargets)) {
                mapper.updateRuleTargets(ruleId, ForwardFlow.idJson(json, nextTargets), operator());
            }
            deviceIds.addAll(ForwardFlow.ids(json, rule.get("deviceIds")));
        }
        publishDevices(List.copyOf(deviceIds));
    }

    /** 目标配置或状态变化后，使所有引用它的设备路由失效。 */
    public void touchTarget(Long targetId) {
        Set<Long> deviceIds = new LinkedHashSet<>();
        mapper.selectRulesByTarget(targetId).forEach(rule -> deviceIds.addAll(ForwardFlow.ids(json, rule.get("deviceIds"))));
        publishDevices(List.copyOf(deviceIds));
    }

    /** 在设备删除事务内解除绑定；事件会等外层事务提交后再清缓存。 */
    public void removeDevice(Long deviceId) {
        for (Map<String, Object> rule : mapper.selectRulesByDevice(deviceId)) {
            List<Long> remaining = ForwardFlow.ids(json, rule.get("deviceIds")).stream()
                    .filter(id -> !id.equals(deviceId)).toList();
            mapper.updateRuleDevices((String) rule.get("id"), ForwardFlow.idJson(json, remaining), operator());
        }
        publishDevices(List.of(deviceId));
    }

    private Map<String, Object> validated(ForwardRuleWriteRequest request) {
        if (request == null) throw new BusinessException("转发规则信息不能为空");
        if (request.enabled() != null && request.enabled() != 0 && request.enabled() != 1) {
            throw new BusinessException("启停状态无效");
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", required(request.name(), "转发名称", 100));
        row.put("enabled", request.enabled() == null ? 0 : request.enabled());
        row.put("deviceIds", ForwardFlow.idJson(json, requireDevices(request.deviceIds())));
        row.put("targetIds", ForwardFlow.idJson(json, requireTargets(request.targetIds())));
        row.put("remark", optional(request.remark(), "备注", 500));
        return row;
    }

    private List<Long> requireDevices(List<Long> ids) {
        if (ids == null) return List.of();
        List<Long> cleaned = ids.stream().distinct().toList();
        for (Long id : cleaned) {
            if (id == null || id <= 0) throw new BusinessException("设备 ID 无效");
            if (devices.selectCodeById(id) == null) throw new BusinessException("设备不存在或已删除：" + id);
        }
        return cleaned;
    }

    private List<Long> requireTargets(List<Long> ids) {
        if (ids == null) return List.of();
        List<Long> cleaned = ids.stream().distinct().toList();
        for (Long id : cleaned) {
            if (id == null || id <= 0) throw new BusinessException("转发目标 ID 无效");
            if (mapper.selectTargetById(id) == null) throw new BusinessException("转发目标不存在或已删除：" + id);
        }
        return cleaned;
    }

    private Set<String> cleanRuleIds(List<String> ids) {
        if (ids == null) return Set.of();
        Set<String> cleaned = new LinkedHashSet<>();
        for (String id : ids) {
            if (id == null || id.isBlank() || id.trim().length() > 36) throw new BusinessException("转发规则 ID 无效");
            cleaned.add(id.trim());
        }
        return cleaned;
    }

    private Map<String, Object> requireRule(String id) {
        Map<String, Object> row = id == null ? null : mapper.selectRuleById(id);
        if (row == null) throw new BusinessException("转发规则不存在或已删除");
        return row;
    }

    private Map<String, Object> normalizeRule(Map<String, Object> source) {
        Map<String, Object> row = new LinkedHashMap<>(source);
        row.put("deviceIds", ForwardFlow.ids(json, source.get("deviceIds")));
        row.put("targetIds", ForwardFlow.ids(json, source.get("targetIds")));
        return row;
    }

    private void publishDevices(List<Long> ids) {
        if (!ids.isEmpty()) events.publishEvent(new ForwardConfigChanged(ids));
    }

    private List<Long> union(List<Long> first, List<Long> second) {
        Set<Long> result = new LinkedHashSet<>(first);
        result.addAll(second);
        return List.copyOf(result);
    }

    private String randomCode() {
        char[] chars = new char[32];
        for (int i = 0; i < chars.length; i++) chars[i] = ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length()));
        chars[0] = LETTERS.charAt(RANDOM.nextInt(LETTERS.length()));
        chars[1] = Character.forDigit(RANDOM.nextInt(10), 10);
        for (int i = chars.length - 1; i > 0; i--) {
            int index = RANDOM.nextInt(i + 1);
            char current = chars[i];
            chars[i] = chars[index];
            chars[index] = current;
        }
        return new String(chars);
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
