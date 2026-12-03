package com.scaffold.business.device.controller;

import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import com.scaffold.business.device.domain.dto.DeviceThingModelWriteRequest;
import com.scaffold.business.device.service.DeviceThingModelService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.List;

@RestController
public class DeviceThingModelController {
    private final DeviceThingModelService service;

    public DeviceThingModelController(DeviceThingModelService service) {
        this.service = service;
    }

    @GetMapping("/api/data-monitor/devices/{deviceId}/thing-model-config")
    @RequiresPermission("data:device:list")
    public R<Map<String, Object>> configuration(@PathVariable Long deviceId) {
        return R.success(service.configuration(deviceId));
    }

    @GetMapping("/api/data-monitor/device-thing-model-graph")
    @RequiresPermission("data:device:list")
    public R<List<Map<String, Object>>> deviceModelGraph() {
        return R.success(service.deviceModelGraph());
    }

    @PutMapping("/api/data-monitor/devices/{deviceId}/thing-model-config")
    @RequiresPermission("data:device:thing-model:config")
    @OperLog(module = "设备管理", action = "配置物模型")
    public R<Void> save(@PathVariable Long deviceId, @RequestBody DeviceThingModelWriteRequest request) {
        service.save(deviceId, request);
        return R.success(null);
    }
}
