package com.scaffold.business.device.controller;

import com.scaffold.business.device.service.HistoryReportService;
import com.scaffold.common.domain.R;
import com.scaffold.framework.audit.OperLog;
import com.scaffold.framework.security.RequiresPermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HistoryReportController {
    private final HistoryReportService service;

    public HistoryReportController(HistoryReportService service) {
        this.service = service;
    }

    @GetMapping("/api/data-monitor/report")
    @RequiresPermission("data:report:list")
    public R<Map<String, Object>> query(@RequestParam(required = false) Long deviceId, @RequestParam long startTime,
            @RequestParam long endTime, @RequestParam(required = false) String granularity) {
        return R.success(service.query(deviceId, startTime, endTime, granularity));
    }

    @PostMapping("/api/data-monitor/report/export")
    @RequiresPermission("data:report:export")
    @OperLog(module = "历史报表", action = "导出")
    public R<Map<String, Object>> submitExport(@RequestBody ExportRequest request) {
        return R.success(service.submitExport(request.deviceId(), request.startTime(), request.endTime(),
                request.granularity()));
    }

    public record ExportRequest(Long deviceId, long startTime, long endTime, String granularity) {
    }

    @GetMapping("/api/data-monitor/report/export/{taskId}")
    @RequiresPermission("data:report:export")
    public R<Map<String, Object>> exportStatus(@PathVariable String taskId) {
        return R.success(service.exportStatus(taskId));
    }

    @GetMapping("/api/data-monitor/report/export/{taskId}/download")
    @RequiresPermission("data:report:export")
    public ResponseEntity<byte[]> exportDownload(@PathVariable String taskId) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"history-report.xlsx\"")
                .body(service.exportXlsx(taskId));
    }
}
