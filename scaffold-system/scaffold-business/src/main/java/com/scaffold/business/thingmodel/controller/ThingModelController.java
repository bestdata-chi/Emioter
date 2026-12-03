package com.scaffold.business.thingmodel.controller;

import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import com.scaffold.business.thingmodel.domain.dto.CalculationValidateRequest;
import com.scaffold.business.thingmodel.domain.dto.ThingModelWriteRequest;
import com.scaffold.system.domain.vo.IdResponse;
import com.scaffold.business.thingmodel.service.ThingModelService;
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
import java.util.Map;

@RestController
@RequestMapping("/api/data-monitor/thing-models")
public class ThingModelController {
    private final ThingModelService service;

    public ThingModelController(ThingModelService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission("data:thing-model:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String dataType) {
        return R.success(service.list(query, keyword, dataType));
    }

    @GetMapping("/calculation-options")
    @RequiresPermission("data:thing-model:list")
    public R<java.util.List<Map<String, Object>>> calculationOptions() {
        return R.success(service.calculationOptions());
    }

    @PostMapping("/calculation/validate")
    @RequiresPermission("data:thing-model:list")
    public R<Map<String, Object>> validateCalculation(@RequestBody CalculationValidateRequest request) {
        return R.success(service.validateCalculation(request));
    }

    @GetMapping("/{id}")
    @RequiresPermission("data:thing-model:list")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.success(service.detail(id));
    }

    @GetMapping("/export")
    @RequiresPermission("data:thing-model:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String dataType) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"thing-models.csv\"")
                .body(service.export(keyword, dataType));
    }

    @PostMapping
    @RequiresPermission("data:thing-model:add")
    @OperLog(module = "物模型", action = "新增")
    public R<IdResponse> create(@RequestBody ThingModelWriteRequest request) {
        return R.success(service.create(request));
    }

    @PutMapping("/{id}")
    @RequiresPermission("data:thing-model:edit")
    @OperLog(module = "物模型", action = "修改")
    public R<Void> update(@PathVariable Long id, @RequestBody ThingModelWriteRequest request) {
        service.update(id, request);
        return R.success(null);
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("data:thing-model:remove")
    @OperLog(module = "物模型", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }
}
