package com.scaffold.business.notify.controller;

import com.scaffold.business.notify.domain.dto.NotifyConfigUpdateRequest;
import com.scaffold.business.notify.service.NotifyConfigService;
import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class NotifyConfigController {
    private final NotifyConfigService service;

    public NotifyConfigController(NotifyConfigService service) {
        this.service = service;
    }

    @GetMapping("/api/notify/config")
    @RequiresPermission("notify:config:list")
    public R<List<Map<String, Object>>> view() {
        return R.success(service.view());
    }

    @PutMapping("/api/notify/config")
    @RequiresPermission("notify:config:edit")
    @OperLog(module = "发送配置", action = "修改")
    public R<Void> update(@RequestBody NotifyConfigUpdateRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        service.update(request == null ? null : request.values(),
                authentication == null ? "system" : String.valueOf(authentication.getPrincipal()));
        return R.success(null);
    }
}
