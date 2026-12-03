package com.scaffold.business.scene.controller;

import com.scaffold.business.scene.domain.dto.SceneWriteRequest;
import com.scaffold.business.scene.service.SceneService;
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
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
public class SceneController {
    private final SceneService service;

    public SceneController(SceneService service) {
        this.service = service;
    }

    @GetMapping("/api/data-monitor/scenes")
    @RequiresPermission("data:scene:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer enabled) {
        return R.success(service.list(query, keyword, enabled));
    }

    @GetMapping("/api/data-monitor/scenes/export")
    @RequiresPermission("data:scene:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer enabled) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"scenes.csv\"")
                .body(service.export(keyword, enabled));
    }

    @GetMapping("/api/data-monitor/scenes/{id}")
    @RequiresPermission("data:scene:list")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.success(service.detail(id));
    }

    @PostMapping("/api/data-monitor/scenes")
    @RequiresPermission("data:scene:add")
    @OperLog(module = "场景联动", action = "新增")
    public R<IdResponse> create(@RequestBody SceneWriteRequest request) {
        return R.success(service.create(request));
    }

    @PutMapping("/api/data-monitor/scenes/{id}")
    @RequiresPermission("data:scene:edit")
    @OperLog(module = "场景联动", action = "修改")
    public R<Void> update(@PathVariable Long id, @RequestBody SceneWriteRequest request) {
        service.update(id, request);
        return R.success(null);
    }

    @PutMapping("/api/data-monitor/scenes/{id}/enabled")
    @RequiresPermission("data:scene:enable")
    @OperLog(module = "场景联动", action = "启停")
    public R<Void> toggle(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        int enabled = body == null || body.get("enabled") == null ? 0 : body.get("enabled");
        if (enabled != 0 && enabled != 1) throw new BusinessException("启停状态无效");
        service.toggle(id, enabled);
        return R.success(null);
    }

    @DeleteMapping("/api/data-monitor/scenes/{id}")
    @RequiresPermission("data:scene:remove")
    @OperLog(module = "场景联动", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }
}
