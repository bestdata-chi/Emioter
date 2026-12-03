package com.scaffold.business.scene.controller;

import com.scaffold.business.scene.domain.dto.AlarmHandleRequest;
import com.scaffold.business.scene.service.AlarmRecordService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/** 告警记录：场景引擎产生，消息中心「告警记录」页读取与处理。 */
@RestController
public class AlarmRecordController {
    private final AlarmRecordService service;

    public AlarmRecordController(AlarmRecordService service) {
        this.service = service;
    }

    @GetMapping("/api/notify/alarms")
    @RequiresPermission("notify:alarm:list")
    public R<PageResult<Map<String, Object>>> list(PageQuery query,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer alarmLevel,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer readStatus,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime) {
        return R.success(service.list(query, keyword, alarmLevel, status, readStatus, startTime, endTime));
    }

    @GetMapping("/api/notify/alarms/export")
    @RequiresPermission("notify:alarm:list")
    public ResponseEntity<String> export(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer alarmLevel,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer readStatus,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"alarms.csv\"")
                .body(service.export(keyword, alarmLevel, status, readStatus, startTime, endTime));
    }

    @GetMapping("/api/notify/alarms/unread-count")
    @RequiresPermission("notify:alarm:list")
    public R<Long> unreadCount() {
        return R.success(service.unreadCount());
    }

    @PutMapping("/api/notify/alarms/{id}/read")
    @RequiresPermission("notify:alarm:read")
    @OperLog(module = "告警记录", action = "标为已读")
    public R<Void> markRead(@PathVariable Long id, @RequestBody(required = false) Map<String, Integer> body) {
        service.markRead(id, body == null ? null : body.get("read"));
        return R.success(null);
    }

    @PutMapping("/api/notify/alarms/read-all")
    @RequiresPermission("notify:alarm:read")
    @OperLog(module = "告警记录", action = "全部标为已读")
    public R<Integer> markAllRead() {
        return R.success(service.markAllRead());
    }

    @PutMapping("/api/notify/alarms/{id}/handle")
    @RequiresPermission("notify:alarm:handle")
    @OperLog(module = "告警记录", action = "处理")
    public R<Void> handle(@PathVariable Long id, @RequestBody AlarmHandleRequest request) {
        service.handle(id, request);
        return R.success(null);
    }

    @DeleteMapping("/api/notify/alarms/{id}")
    @RequiresPermission("notify:alarm:remove")
    @OperLog(module = "告警记录", action = "删除")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.success(null);
    }
}
