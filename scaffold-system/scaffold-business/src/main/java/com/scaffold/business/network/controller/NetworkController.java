package com.scaffold.business.network.controller;

import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import com.scaffold.business.network.domain.dto.NetworkWriteRequest;
import com.scaffold.business.network.domain.dto.NetworkCredentialResponse;
import com.scaffold.business.network.service.NetworkService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
public class NetworkController {
    private final NetworkService service;

    public NetworkController(NetworkService service) {
        this.service = service;
    }

    @GetMapping("/api/data-monitor/networks")
    @RequiresPermission("data:network:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer status) {
        return R.success(service.list(query, keyword, type, status));
    }

    @GetMapping("/api/data-monitor/networks/options")
    @RequiresPermission("data:device:list")
    public R<List<Map<String, Object>>> options() {
        return R.success(service.options());
    }

    @GetMapping("/api/data-monitor/networks/{id}/connections")
    @RequiresPermission("data:network:list")
    public R<PageResult<Map<String, Object>>> connections(@PathVariable Long id, PageQuery query,
            @RequestParam(required = false) String ip, @RequestParam(required = false) Integer connected) {
        return R.success(service.connections(id, query, ip, connected));
    }

    @GetMapping("/api/data-monitor/networks/export")
    @RequiresPermission("data:network:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type, @RequestParam(required = false) Integer status) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"networks.csv\"")
                .body(service.export(keyword, type, status));
    }

    @PostMapping("/api/data-monitor/networks")
    @RequiresPermission("data:network:add")
    @OperLog(module = "网络组件", action = "新增")
    public R<NetworkCredentialResponse> create(@RequestBody NetworkWriteRequest request) {
        return R.success(service.create(request));
    }

    @PutMapping("/api/data-monitor/networks/{id}")
    @RequiresPermission("data:network:edit")
    @OperLog(module = "网络组件", action = "修改")
    public R<NetworkCredentialResponse> update(@PathVariable Long id, @RequestBody NetworkWriteRequest request) {
        return R.success(service.update(id, request));
    }

    @DeleteMapping("/api/data-monitor/networks/{id}")
    @RequiresPermission("data:network:remove")
    @OperLog(module = "网络组件", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }
}
