package com.scaffold.business.industry.controller;

import com.scaffold.business.industry.domain.dto.PointTypeTemplateWriteRequest;
import com.scaffold.business.industry.service.PointTypeTemplateService;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
public class PointTypeTemplateController {
    private final PointTypeTemplateService service;

    public PointTypeTemplateController(PointTypeTemplateService service) {
        this.service = service;
    }

    @GetMapping("/api/industry/point-type-templates")
    @RequiresPermission("industry:measurement-template:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query,
            @RequestParam String projectId, @RequestParam(required = false) String keyword) {
        return R.success(service.list(query, projectId, keyword));
    }

    @GetMapping("/api/industry/point-type-templates/bases")
    @RequiresPermission("industry:measurement-template:list")
    public R<List<Map<String, Object>>> bases() {
        return R.success(service.bases());
    }

    @GetMapping("/api/industry/point-type-templates/export")
    @RequiresPermission("industry:measurement-template:list")
    public ResponseEntity<String> export(@RequestParam String projectId, @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"point-type-templates.csv\"")
                .body(service.export(projectId, keyword));
    }

    @PostMapping("/api/industry/point-type-templates")
    @RequiresPermission("industry:measurement-template:add")
    @OperLog(module = "测点模版", action = "新增")
    public R<String> create(@RequestParam String projectId, @RequestBody PointTypeTemplateWriteRequest request) {
        return R.success(service.create(projectId, request));
    }

    @PostMapping("/api/industry/point-type-templates/batch")
    @RequiresPermission("industry:measurement-template:add")
    @OperLog(module = "测点模版", action = "从基础模版生成")
    public R<Void> createBatch(@RequestParam String projectId, @RequestBody List<PointTypeTemplateWriteRequest> requests) {
        service.createBatch(projectId, requests);
        return R.success(null);
    }

    @PutMapping("/api/industry/point-type-templates/{id}")
    @RequiresPermission("industry:measurement-template:edit")
    @OperLog(module = "测点模版", action = "修改")
    public R<Void> update(@PathVariable String id, @RequestParam String projectId,
            @RequestBody PointTypeTemplateWriteRequest request) {
        service.update(projectId, id, request);
        return R.success(null);
    }

    @DeleteMapping("/api/industry/point-type-templates/{id}")
    @RequiresPermission("industry:measurement-template:remove")
    @OperLog(module = "测点模版", action = "删除")
    public R<Void> delete(@PathVariable String id, @RequestParam String projectId) {
        service.delete(projectId, id);
        return R.success(null);
    }
}
