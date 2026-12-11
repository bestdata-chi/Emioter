package com.scaffold.business.dashboard.controller;

import com.scaffold.business.dashboard.service.WorkbenchService;
import com.scaffold.common.domain.R;
import com.scaffold.framework.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/data-monitor/workbench")
public class WorkbenchController {
    private final WorkbenchService service;

    public WorkbenchController(WorkbenchService service) {
        this.service = service;
    }

    /** 工作台实时监测读数：设备档案 + 物模型测点 + 时序库最新值，短时缓存。 */
    @GetMapping("/measurements")
    @RequiresPermission("data:device:list")
    public R<Map<String, Object>> measurements() {
        return R.success(service.measurements());
    }
}
