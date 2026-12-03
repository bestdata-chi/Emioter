package com.scaffold.business.forward.controller;

import com.scaffold.business.forward.domain.dto.ForwardRuleWriteRequest;
import com.scaffold.business.forward.domain.dto.ForwardTargetWriteRequest;
import com.scaffold.business.forward.service.ForwardRecordService;
import com.scaffold.business.forward.service.ForwardRuleService;
import com.scaffold.business.forward.service.ForwardTargetService;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import com.scaffold.system.domain.vo.IdResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/data-monitor/forward")
public class ForwardController {
    private final ForwardRuleService rules;
    private final ForwardTargetService targets;
    private final ForwardRecordService records;

    public ForwardController(ForwardRuleService rules, ForwardTargetService targets, ForwardRecordService records) {
        this.rules = rules;
        this.targets = targets;
        this.records = records;
    }

    @GetMapping("/rules")
    @RequiresPermission("data:forward:list")
    public R<PageResult<Map<String, Object>>> ruleList(PageQuery query,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer enabled) {
        return R.success(rules.list(query, keyword, enabled));
    }

    @GetMapping("/rules/options")
    @RequiresPermission("data:forward-target:list")
    public R<List<Map<String, Object>>> ruleOptions() {
        return R.success(rules.options());
    }

    @GetMapping("/rules/graph")
    @RequiresPermission("data:forward:list")
    public R<Map<String, Object>> ruleGraph() {
        return R.success(rules.graph());
    }

    @GetMapping("/rules/export")
    @RequiresPermission("data:forward:list")
    public ResponseEntity<String> exportRules(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer enabled) {
        return csv("forward-rules.csv", rules.export(keyword, enabled));
    }

    @GetMapping("/rules/{id}")
    @RequiresPermission("data:forward:list")
    public R<Map<String, Object>> ruleDetail(@PathVariable String id) {
        return R.success(rules.detail(id));
    }

    @PostMapping("/rules")
    @RequiresPermission("data:forward:add")
    @OperLog(module = "数据转发", action = "新增规则")
    public R<Map<String, String>> createRule(@RequestBody ForwardRuleWriteRequest request) {
        return R.success(rules.create(request));
    }

    @PutMapping("/rules/{id}")
    @RequiresPermission("data:forward:edit")
    @OperLog(module = "数据转发", action = "修改规则")
    public R<Void> updateRule(@PathVariable String id, @RequestBody ForwardRuleWriteRequest request) {
        rules.update(id, request);
        return R.success(null);
    }

    @PutMapping("/rules/{id}/devices")
    @RequiresPermission("data:forward:config")
    @OperLog(module = "数据转发", action = "配置设备")
    public R<Void> configureDevices(@PathVariable String id,
            @RequestBody ForwardRuleWriteRequest.DevicesRequest request) {
        rules.configureDevices(id, request == null ? null : request.deviceIds());
        return R.success(null);
    }

    @PutMapping("/rules/{id}/enabled")
    @RequiresPermission("data:forward:enable")
    @OperLog(module = "数据转发", action = "启停规则")
    public R<Void> toggleRule(@PathVariable String id, @RequestBody Map<String, Integer> body) {
        int enabled = body == null || body.get("enabled") == null ? 0 : body.get("enabled");
        if (enabled != 0 && enabled != 1) throw new BusinessException("启停状态无效");
        rules.toggle(id, enabled);
        return R.success(null);
    }

    @DeleteMapping("/rules/{id}")
    @RequiresPermission("data:forward:remove")
    @OperLog(module = "数据转发", action = "删除规则")
    public R<Void> deleteRule(@PathVariable String id) {
        rules.delete(id);
        return R.success(null);
    }

    @GetMapping("/targets")
    @RequiresPermission("data:forward-target:list")
    public R<PageResult<Map<String, Object>>> targetList(PageQuery query,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String protocol,
            @RequestParam(required = false) Integer status) {
        return R.success(targets.list(query, keyword, protocol, status));
    }

    @GetMapping("/targets/export")
    @RequiresPermission("data:forward-target:list")
    public ResponseEntity<String> exportTargets(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String protocol, @RequestParam(required = false) Integer status) {
        return csv("forward-targets.csv", targets.export(keyword, protocol, status));
    }

    @PostMapping("/targets")
    @RequiresPermission("data:forward-target:add")
    @OperLog(module = "数据转发", action = "新增目标")
    public R<IdResponse> createTarget(@RequestBody ForwardTargetWriteRequest request) {
        return R.success(targets.create(request));
    }

    @PutMapping("/targets/{id}")
    @RequiresPermission("data:forward-target:edit")
    @OperLog(module = "数据转发", action = "修改目标")
    public R<Void> updateTarget(@PathVariable Long id, @RequestBody ForwardTargetWriteRequest request) {
        targets.update(id, request);
        return R.success(null);
    }

    @PutMapping("/targets/{id}/rules")
    @RequiresPermission("data:forward-target:edit")
    @OperLog(module = "数据转发", action = "绑定规则")
    public R<Void> bindRules(@PathVariable Long id, @RequestBody ForwardTargetWriteRequest.RulesRequest request) {
        rules.bindTarget(id, request == null ? null : request.ruleIds());
        return R.success(null);
    }

    @DeleteMapping("/targets/{id}")
    @RequiresPermission("data:forward-target:remove")
    @OperLog(module = "数据转发", action = "删除目标")
    public R<Void> deleteTarget(@PathVariable Long id) {
        targets.delete(id);
        return R.success(null);
    }

    @PostMapping("/targets/{id}/probe")
    @RequiresPermission("data:forward-target:edit")
    @OperLog(module = "数据转发", action = "测试发送")
    public R<Map<String, Object>> probeTarget(@PathVariable Long id) {
        return R.success(targets.probe(id));
    }

    @GetMapping("/records")
    @RequiresPermission("data:forward:list")
    public R<PageResult<Map<String, Object>>> recordList(PageQuery query,
            @RequestParam(required = false) String ruleId, @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer status) {
        return R.success(records.list(query, ruleId, targetId, keyword, status));
    }

    @GetMapping("/records/export")
    @RequiresPermission("data:forward:list")
    public ResponseEntity<String> exportRecords(@RequestParam(required = false) String ruleId,
            @RequestParam(required = false) Long targetId, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        return csv("forward-records.csv", records.export(ruleId, targetId, keyword, status));
    }

    private ResponseEntity<String> csv(String filename, String body) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"").body(body);
    }
}
