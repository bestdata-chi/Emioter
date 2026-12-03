package com.scaffold.business.device.controller;

import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import com.scaffold.business.device.domain.dto.DeviceWriteRequest;
import com.scaffold.system.domain.vo.IdResponse;
import com.scaffold.business.device.service.DeviceService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;

@RestController
public class DeviceController {
    private final DeviceService service;

    public DeviceController(DeviceService service) {
        this.service = service;
    }

    @GetMapping("/api/data-monitor/devices")
    @RequiresPermission("data:device:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category, @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long groupId) {
        return R.success(service.list(query, keyword, category, status, groupId));
    }

    @GetMapping("/api/data-monitor/devices/export")
    @RequiresPermission("data:device:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category, @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long groupId) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"devices.csv\"")
                .body(service.export(keyword, category, status, groupId));
    }

    @GetMapping("/api/data-monitor/devices/{id}/real-time-data")
    @RequiresPermission("data:device:list")
    public R<Map<String, Map<String, Object>>> realTimeData(@PathVariable Long id) {
        return R.success(service.getThingModelNowData(id));
    }

    @GetMapping("/api/data-monitor/devices/{id}/history")
    @RequiresPermission("data:device:list")
    public R<List<Map<String, Object>>> history(@PathVariable Long id,
            @RequestParam(required = false) String sensorId, @RequestParam long startTime, @RequestParam long endTime) {
        return R.success(service.history(id, sensorId, startTime, endTime));
    }

    @PostMapping("/api/data-monitor/devices")
    @RequiresPermission("data:device:add")
    @OperLog(module = "设备管理", action = "新增")
    public R<IdResponse> create(@RequestBody DeviceWriteRequest request) {
        return R.success(service.create(request));
    }

    @PutMapping("/api/data-monitor/devices/{id}")
    @RequiresPermission("data:device:edit")
    @OperLog(module = "设备管理", action = "修改")
    public R<Void> update(@PathVariable Long id, @RequestBody DeviceWriteRequest request) {
        service.update(id, request);
        return R.success(null);
    }

    @DeleteMapping("/api/data-monitor/devices/{id}")
    @RequiresPermission("data:device:remove")
    @OperLog(module = "设备管理", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }

    @GetMapping("/api/public/devices/{token}")
    public R<Map<String, Object>> publicDetail(@PathVariable String token) {
        return R.success(service.publicDetail(token));
    }

    @GetMapping("/api/public/devices/{token}/real-time-data")
    public R<Map<String, Map<String, Object>>> publicRealTimeData(@PathVariable String token) {
        return R.success(service.publicRealTimeData(token));
    }
}
