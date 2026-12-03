package com.scaffold.business.notify.controller;

import com.scaffold.business.notify.domain.dto.NotifyTemplateTestRequest;
import com.scaffold.business.notify.domain.dto.NotifyTemplateWriteRequest;
import com.scaffold.business.notify.service.NotifyService;
import com.scaffold.business.notify.service.NotifyTemplateService;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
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
public class NotifyTemplateController {
    private final NotifyTemplateService service;
    private final NotifyService notifyService;

    public NotifyTemplateController(NotifyTemplateService service, NotifyService notifyService) {
        this.service = service;
        this.notifyService = notifyService;
    }

    @GetMapping("/api/notify/templates")
    @RequiresPermission("notify:template:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer type, @RequestParam(required = false) String platform,
            @RequestParam(required = false) Integer status) {
        return R.success(service.list(query, keyword, type, platform, status));
    }

    @GetMapping("/api/notify/templates/export")
    @RequiresPermission("notify:template:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer type, @RequestParam(required = false) String platform,
            @RequestParam(required = false) Integer status) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"notify-templates.csv\"")
                .body(service.export(keyword, type, platform, status));
    }

    @PostMapping("/api/notify/templates")
    @RequiresPermission("notify:template:add")
    @OperLog(module = "消息模板", action = "新增")
    public R<IdResponse> create(@RequestBody NotifyTemplateWriteRequest request) {
        return R.success(service.create(request));
    }

    @PutMapping("/api/notify/templates/{id}")
    @RequiresPermission("notify:template:edit")
    @OperLog(module = "消息模板", action = "修改")
    public R<Void> update(@PathVariable Long id, @RequestBody NotifyTemplateWriteRequest request) {
        service.update(id, request);
        return R.success(null);
    }

    @DeleteMapping("/api/notify/templates/{id}")
    @RequiresPermission("notify:template:remove")
    @OperLog(module = "消息模板", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }

    @PostMapping("/api/notify/templates/{id}/test")
    @RequiresPermission("notify:template:test")
    @OperLog(module = "消息模板", action = "测试发送")
    public R<Map<String, Object>> testSend(@PathVariable Long id, @RequestBody NotifyTemplateTestRequest request) {
        NotifyService.SendResult result = notifyService.testSend(id, request);
        return R.success(Map.of("ok", result.ok(), "message", result.message(),
                "bizId", result.bizId() == null ? "" : result.bizId()));
    }
}
