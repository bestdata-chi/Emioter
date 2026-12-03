package com.scaffold.business.device.controller;

import com.scaffold.business.device.domain.dto.DeviceGroupWriteRequest;
import com.scaffold.business.device.service.DeviceGroupService;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
public class DeviceGroupController {
    private final DeviceGroupService service;

    public DeviceGroupController(DeviceGroupService service) {
        this.service = service;
    }

    @GetMapping("/api/data-monitor/device-groups")
    @RequiresPermission("data:device-group:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer status) {
        return R.success(service.list(query, keyword, status));
    }

    @GetMapping("/api/data-monitor/device-groups/options")
    @RequiresPermission("data:device:list")
    public R<List<Map<String, Object>>> options() {
        return R.success(service.options());
    }

    @GetMapping("/api/data-monitor/device-groups/export")
    @RequiresPermission("data:device-group:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"device-groups.csv\"")
                .body(service.export(keyword, status));
    }

    @PostMapping("/api/data-monitor/device-groups")
    @RequiresPermission("data:device-group:add")
    @OperLog(module = "设备分组", action = "新增")
    public R<IdResponse> create(@RequestBody DeviceGroupWriteRequest request) {
        return R.success(service.create(request));
    }

    @PutMapping("/api/data-monitor/device-groups/{id}")
    @RequiresPermission("data:device-group:edit")
    @OperLog(module = "设备分组", action = "修改")
    public R<Void> update(@PathVariable Long id, @RequestBody DeviceGroupWriteRequest request) {
        service.update(id, request);
        return R.success(null);
    }

    @DeleteMapping("/api/data-monitor/device-groups/{id}")
    @RequiresPermission("data:device-group:remove")
    @OperLog(module = "设备分组", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }
}
